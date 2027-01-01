package com.timeblock.issue.service;

import com.timeblock.common.client.AuthClient;
import com.timeblock.common.client.AuthClient.Account;
import com.timeblock.common.client.RepositoryClient;
import com.timeblock.common.dto.Permission;
import com.timeblock.common.dto.RepoAccess;
import com.timeblock.common.event.DomainEvent;
import com.timeblock.common.event.Outbox;
import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import com.timeblock.issue.dto.IssueDtos.*;
import com.timeblock.issue.repository.IssueRepository;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class IssueService {
    private final IssueRepository issues;
    private final RepositoryClient repositories;
    private final AuthClient auth;
    private final Outbox outbox;

    public IssueService(IssueRepository issues, RepositoryClient repositories, AuthClient auth, Outbox outbox) {
        this.issues = issues;
        this.repositories = repositories;
        this.auth = auth;
        this.outbox = outbox;
    }

    private RepoAccess repo(String owner, String name, CurrentUser user) {
        RepoAccess access = repositories.byName(owner, name, CurrentUser.idOf(user));
        if (access.permission() == Permission.NONE) throw ApiException.notFound("Repository not found");
        return access;
    }

    private static boolean maintainer(RepoAccess repo) { return repo.permission().atLeast(Permission.WRITE); }

    public List<Issue> list(String owner, String name, CurrentUser user, String status, String label, String q) {
        return issues.list(repo(owner, name, user).id(), status, label, q);
    }

    public List<Issue> assigned(CurrentUser user) {
        return issues.assignedTo(user.id()).stream().filter(i -> {
            try {
                return repositories.byId(i.issue().repositoryId(), user.id()).permission() != Permission.NONE;
            } catch (feign.FeignException.NotFound e) {
                return false;
            }
        }).toList();
    }

    /** Assignees must be able to see the repository. */
    private List<Account> assignable(RepoAccess repo, List<String> usernames) {
        return usernames.stream().distinct().map(name -> {
            Account account = auth.byUsername(name);
            if (repositories.byId(repo.id(), account.id()).permission() == Permission.NONE) {
                throw ApiException.badRequest(name + " does not have access to this repository");
            }
            return account;
        }).toList();
    }

    public Issue create(String owner, String name, CurrentUser user, Create request) {
        RepoAccess repo = repo(owner, name, user);
        boolean triage = maintainer(repo);
        boolean wantsTriage = (request.labels() != null && !request.labels().isEmpty())
                || (request.assignees() != null && !request.assignees().isEmpty());
        if (wantsTriage && !triage) throw ApiException.forbidden("Only maintainers can label or assign issues");
        Row row = issues.insert(repo, user, request.title(), request.body(),
                triage && request.priority() != null ? request.priority() : "MEDIUM");
        if (wantsTriage) {
            if (request.labels() != null) issues.labels(row.id(), request.labels());
            if (request.assignees() != null) issues.assignees(row.id(), assignable(repo, request.assignees()));
        }
        announce("IssueCreated", repo, row, user);
        return issues.hydrate(row);
    }

    public Detail detail(String owner, String name, int number, CurrentUser user) {
        RepoAccess repo = repo(owner, name, user);
        Row row = issues.find(repo.id(), number);
        boolean own = user != null && row.authorId().equals(user.id());
        return new Detail(issues.hydrate(row), issues.comments(row.id()), own || maintainer(repo), maintainer(repo),
                repo.permission() == Permission.ADMIN);
    }

    public void update(String owner, String name, int number, CurrentUser user, Update r) {
        RepoAccess repo = repo(owner, name, user);
        Row row = issues.find(repo.id(), number);
        boolean own = row.authorId().equals(user.id());
        if (!own && !maintainer(repo)) throw ApiException.forbidden("Only the author or a maintainer can edit this issue");
        if ((r.priority() != null || r.labels() != null || r.assignees() != null) && !maintainer(repo)) {
            throw ApiException.forbidden("Only maintainers can triage issues");
        }
        String status = Objects.requireNonNullElse(r.status(), row.status());
        issues.update(row.id(), Objects.requireNonNullElse(r.title(), row.title()),
                Objects.requireNonNullElse(r.body(), row.body() == null ? "" : row.body()), status,
                Objects.requireNonNullElse(r.priority(), row.priority()));
        if (r.labels() != null) issues.labels(row.id(), r.labels());
        if (r.assignees() != null) {
            issues.assignees(row.id(), assignable(repo, r.assignees()));
            announce("IssueAssigned", repo, row, user);
        }
        if (!status.equals(row.status())) {
            announce("CLOSED".equals(status) ? "IssueClosed" : "IssueReopened", repo, row, user);
        }
    }

    public void comment(String owner, String name, int number, CurrentUser user, String body) {
        RepoAccess repo = repo(owner, name, user);
        Row row = issues.find(repo.id(), number);
        issues.comment(row.id(), user, body);
        announce("IssueCommented", repo, row, user);
    }

    public void delete(String owner, String name, int number, CurrentUser user) {
        RepoAccess repo = repo(owner, name, user);
        if (repo.permission() != Permission.ADMIN) throw ApiException.forbidden("Only repository admins can delete issues");
        issues.delete(issues.find(repo.id(), number).id());
    }

    private void announce(String type, RepoAccess repo, Row row, CurrentUser actor) {
        var recipients = new LinkedHashSet<UUID>(issues.participants(row.id()));
        recipients.add(repo.ownerId());
        recipients.add(row.authorId());
        recipients.remove(actor.id());
        outbox.add(DomainEvent.of(type, actor.id(), actor.username(), Map.of(
                "repositoryId", repo.id(), "repository", repo.fullName(), "private", repo.isPrivate(),
                "number", row.number(), "title", row.title(), "recipients", List.copyOf(recipients))));
    }
}
