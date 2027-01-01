package com.timeblock.repository.service;

import com.timeblock.common.config.JsonCache;
import com.timeblock.common.dto.BranchRule;
import com.timeblock.common.dto.Permission;
import com.timeblock.common.dto.RepoAccess;
import com.timeblock.common.event.DomainEvent;
import com.timeblock.common.event.Outbox;
import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import com.timeblock.repository.client.GitAdminClient;
import com.timeblock.repository.dto.RepoDtos;
import com.timeblock.repository.entity.Repo;
import com.timeblock.repository.mapper.RepoMapper;
import com.timeblock.repository.repository.RepoRelations;
import com.timeblock.repository.repository.RepoRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Transactional
public class RepoService {
    private static final Logger log = LoggerFactory.getLogger(RepoService.class);
    private static final UUID ANONYMOUS = new UUID(0, 0);

    private final RepoRepository repos;
    private final RepoRelations relations;
    private final RepoMapper mapper;
    private final GitAdminClient git;
    private final Outbox outbox;
    private final JsonCache cache;

    public RepoService(RepoRepository repos, RepoRelations relations, RepoMapper mapper, GitAdminClient git,
                       Outbox outbox, JsonCache cache) {
        this.repos = repos;
        this.relations = relations;
        this.mapper = mapper;
        this.git = git;
        this.outbox = outbox;
        this.cache = cache;
    }

    public Permission permissionOf(Repo repo, UUID user) {
        if (user != null && repo.getOwnerId().equals(user)) return Permission.ADMIN;
        Permission granted = user == null ? Permission.NONE : relations.permission(repo.getId(), user);
        if (granted == Permission.NONE && !repo.isPrivateRepo()) return Permission.READ;
        return granted;
    }

    /** Missing and forbidden look identical so private names cannot be probed. */
    private Repo require(String owner, String name, CurrentUser user, Permission needed) {
        Repo repo = repos.findByOwnerNameIgnoreCaseAndNameIgnoreCase(owner, name).orElse(null);
        Permission have = repo == null ? Permission.NONE : permissionOf(repo, CurrentUser.idOf(user));
        if (have == Permission.NONE) throw ApiException.notFound("Repository not found");
        if (!have.atLeast(needed)) throw ApiException.forbidden("You do not have " + needed + " access");
        return repo;
    }

    private Repo newRepo(CurrentUser user, String name) {
        if (repos.findByOwnerNameIgnoreCaseAndNameIgnoreCase(user.username(), name).isPresent()) {
            throw ApiException.conflict("You already have a repository named " + name);
        }
        Repo repo = new Repo();
        repo.setOwnerId(user.id());
        repo.setOwnerName(user.username());
        repo.setName(name);
        return repo;
    }

    private void announceCreated(Repo repo, CurrentUser user) {
        relations.add("repository_watchers", repo.getId(), user.id());
        outbox.add(DomainEvent.of("RepositoryCreated", user.id(), user.username(), eventData(repo, List.of())));
    }

    private Map<String, Object> eventData(Repo repo, List<UUID> recipients) {
        return Map.of("repositoryId", repo.getId(), "repository", repo.getOwnerName() + "/" + repo.getName(),
                "private", repo.isPrivateRepo(), "recipients", recipients);
    }

    public RepoDtos.Repository create(CurrentUser user, RepoDtos.Create request) {
        Repo repo = newRepo(user, request.name());
        repo.setDescription(request.description());
        repo.setPrivateRepo(request.isPrivate());
        repos.saveAndFlush(repo);
        String readme = request.initReadme()
                ? "# " + request.name() + "\n\n" + (request.description() == null ? "" : request.description() + "\n") : null;
        deleteStorageOnRollback(repo.getStorageKey());
        git.init(new GitAdminClient.Init(repo.getStorageKey(), repo.getDefaultBranch(), readme, user.username()));
        announceCreated(repo, user);
        return mapper.map(repo);
    }

    public RepoDtos.Repository fork(CurrentUser user, String owner, String name, RepoDtos.Fork request) {
        Repo source = require(owner, name, user, Permission.READ);
        Repo fork = newRepo(user, request.name() == null ? source.getName() : request.name());
        fork.setDescription(source.getDescription());
        fork.setPrivateRepo(source.isPrivateRepo());
        fork.setDefaultBranch(source.getDefaultBranch());
        fork.setForkedFromId(source.getId());
        repos.saveAndFlush(fork);
        deleteStorageOnRollback(fork.getStorageKey());
        git.fork(source.getStorageKey(), fork.getStorageKey());
        relations.recordFork(fork.getId(), source.getId(), user.id());
        cache.evict("repo:" + source.getId());
        announceCreated(fork, user);
        return mapper.map(fork);
    }

    private void deleteStorageOnRollback(UUID key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) deleteStorage(key);
            }
        });
    }

    private void deleteStorage(UUID key) {
        try {
            git.delete(key);
        } catch (Exception e) {
            log.warn("Storage {} will be removed when the deletion event is processed: {}", key, e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public RepoDtos.Detail get(String owner, String name, CurrentUser user) {
        Repo repo = require(owner, name, user, Permission.READ);
        UUID id = CurrentUser.idOf(user);
        var view = cache.get("repo:" + repo.getId(), RepoDtos.Repository.class, () -> mapper.map(repo));
        return new RepoDtos.Detail(view, permissionOf(repo, id).name(), relations.has("repository_stars", repo.getId(), id),
                relations.has("repository_watchers", repo.getId(), id));
    }

    @Transactional(readOnly = true)
    public RepoDtos.Page search(CurrentUser user, String owner, String q, boolean mine, int page) {
        UUID viewer = user == null ? ANONYMOUS : user.id();
        var result = repos.search(viewer, owner, q, mine && user != null, PageRequest.of(Math.max(page, 0), 20));
        return new RepoDtos.Page(result.map(mapper::map).getContent(), result.getTotalElements(), result.getNumber());
    }

    public RepoDtos.Repository update(String owner, String name, CurrentUser user, RepoDtos.Update request) {
        Repo repo = require(owner, name, user, Permission.ADMIN);
        if (request.description() != null) repo.setDescription(request.description());
        if (request.isPrivate() != null) {
            // A fork must not be used to publish someone else's private code.
            boolean leaks = !request.isPrivate() && repo.getForkedFromId() != null && repos.findById(repo.getForkedFromId())
                    .filter(parent -> parent.isPrivateRepo() && !parent.getOwnerId().equals(user.id())).isPresent();
            if (leaks) throw ApiException.forbidden("A fork of another user's private repository cannot be made public");
            repo.setPrivateRepo(request.isPrivate());
        }
        if (request.defaultBranch() != null && !request.defaultBranch().equals(repo.getDefaultBranch())) {
            git.setDefaultBranch(repo.getStorageKey(), request.defaultBranch()); // rejects unknown branches
            repo.setDefaultBranch(request.defaultBranch());
        }
        repos.saveAndFlush(repo);
        cache.evict("repo:" + repo.getId());
        return mapper.map(repo);
    }

    public void delete(String owner, String name, CurrentUser user) {
        Repo repo = require(owner, name, user, Permission.ADMIN);
        var data = new java.util.HashMap<>(eventData(repo, List.of()));
        data.put("storageKey", repo.getStorageKey());
        outbox.add(DomainEvent.of("RepositoryDeleted", user.id(), user.username(), data));
        repos.delete(repo);
        cache.evict("repo:" + repo.getId());
        UUID key = repo.getStorageKey();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() { deleteStorage(key); }
        });
    }

    public void star(String owner, String name, CurrentUser user, boolean on) {
        Repo repo = require(owner, name, user, Permission.READ);
        if (!on) relations.remove("repository_stars", repo.getId(), user.id());
        else if (relations.add("repository_stars", repo.getId(), user.id())) {
            outbox.add(DomainEvent.of("RepositoryStarred", user.id(), user.username(),
                    eventData(repo, List.of(repo.getOwnerId()))));
        }
        cache.evict("repo:" + repo.getId());
    }

    public void watch(String owner, String name, CurrentUser user, boolean on) {
        Repo repo = require(owner, name, user, Permission.READ);
        if (on) relations.add("repository_watchers", repo.getId(), user.id());
        else relations.remove("repository_watchers", repo.getId(), user.id());
        cache.evict("repo:" + repo.getId());
    }

    @Transactional(readOnly = true)
    public List<BranchRule> rules(String owner, String name, CurrentUser user) {
        return relations.rules(require(owner, name, user, Permission.READ).getId());
    }

    public void saveRule(String owner, String name, CurrentUser user, RepoDtos.Rule r) {
        Repo repo = require(owner, name, user, Permission.ADMIN);
        relations.saveRule(repo.getId(), new BranchRule(r.pattern(), r.requirePullRequest(), r.requiredApprovals(), r.allowForcePush()));
    }

    public void deleteRule(String owner, String name, CurrentUser user, String pattern) {
        relations.deleteRule(require(owner, name, user, Permission.ADMIN).getId(), pattern);
    }

    @Transactional(readOnly = true)
    public RepoAccess access(Repo repo, UUID userId) {
        return new RepoAccess(repo.getId(), repo.getOwnerId(), repo.getOwnerName(), repo.getName(),
                repo.getStorageKey().toString(), repo.isPrivateRepo(), repo.getDefaultBranch(),
                permissionOf(repo, userId), relations.rules(repo.getId()));
    }
}
