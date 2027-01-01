package com.timeblock.collaboration.service;

import com.timeblock.collaboration.client.GitMergeClient;
import com.timeblock.collaboration.dto.CollabDtos.*;
import com.timeblock.collaboration.repository.PullRequestRepository;
import com.timeblock.common.dto.BranchRule;
import com.timeblock.common.dto.Permission;
import com.timeblock.common.dto.RepoAccess;
import com.timeblock.common.event.DomainEvent;
import com.timeblock.common.event.Outbox;
import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PullRequestService {
    private final PullRequestRepository pulls;
    private final RepoGuard guard;
    private final GitMergeClient git;
    private final Outbox outbox;

    public PullRequestService(PullRequestRepository pulls, RepoGuard guard, GitMergeClient git, Outbox outbox) {
        this.pulls = pulls;
        this.guard = guard;
        this.git = git;
        this.outbox = outbox;
    }

    public List<PullRequest> list(String owner, String name, CurrentUser user, String status) {
        return pulls.list(guard.require(owner, name, user, Permission.READ).id(), status);
    }

    public PullRequest open(String owner, String name, CurrentUser user, OpenPull request) {
        RepoAccess repo = guard.require(owner, name, user, Permission.READ);
        if (request.base().equals(request.head())) throw ApiException.badRequest("Choose two different branches");
        var comparison = git.compare(repo.storageKey(), request.base(), request.head());
        if (comparison.ahead() == 0) throw ApiException.badRequest("There are no commits to merge");
        if (pulls.openExists(repo.id(), request.base(), request.head())) {
            throw ApiException.conflict("A pull request for these branches is already open");
        }
        PullRequest pull = pulls.insert(repo, user, request);
        announce("PullRequestCreated", repo, pull, user);
        return pull;
    }

    public PullDetail detail(String owner, String name, int number, CurrentUser user) {
        RepoAccess repo = guard.require(owner, name, user, Permission.READ);
        PullRequest pull = pulls.find(repo.id(), number, false);
        Comparison comparison = null;
        var blockers = new ArrayList<String>();
        var reviews = pulls.reviews(pull.id());
        int required = requiredApprovals(repo, pull.baseBranch());
        int approvals = 0;
        if ("OPEN".equals(pull.status())) {
            try {
                comparison = git.compare(repo.storageKey(), pull.baseBranch(), pull.headBranch());
                approvals = approvals(reviews, pull, comparison.headSha());
                blockers.addAll(blockers(reviews, pull, comparison, required, approvals));
            } catch (feign.FeignException.NotFound e) {
                blockers.add("A branch of this pull request no longer exists");
            }
        }
        boolean canMerge = "OPEN".equals(pull.status()) && blockers.isEmpty() && repo.permission().atLeast(Permission.WRITE);
        return new PullDetail(pull, comparison, reviews, pulls.comments(pull.id()), approvals, required, blockers, canMerge);
    }

    private static int requiredApprovals(RepoAccess repo, String branch) {
        return repo.rules().stream().filter(r -> r.matches(branch)).mapToInt(BranchRule::requiredApprovals).max().orElse(0);
    }

    /** Latest verdict per authorised reviewer. Comment-only reviews do not change a verdict. */
    static Map<UUID, Review> verdicts(List<Review> reviews, UUID author) {
        var latest = new LinkedHashMap<UUID, Review>();
        for (Review r : reviews) {
            if (r.authoritative() && !r.reviewerId().equals(author) && !"COMMENTED".equals(r.state())) latest.put(r.reviewerId(), r);
        }
        return latest;
    }

    /** Approvals of an earlier head commit are stale and do not count. */
    static int approvals(List<Review> reviews, PullRequest pull, String headSha) {
        return (int) verdicts(reviews, pull.authorId()).values().stream()
                .filter(r -> "APPROVED".equals(r.state()) && r.commitSha().equals(headSha)).count();
    }

    static List<String> blockers(List<Review> reviews, PullRequest pull, Comparison comparison, int required, int approvals) {
        var out = new ArrayList<String>();
        if (comparison.ahead() == 0) out.add("There is nothing left to merge");
        else if (!comparison.mergeable()) out.add("Merge conflicts: " + String.join(", ", comparison.conflicts()));
        if (verdicts(reviews, pull.authorId()).values().stream().anyMatch(r -> "CHANGES_REQUESTED".equals(r.state()))) {
            out.add("A reviewer requested changes");
        }
        if (approvals < required) out.add("Needs " + (required - approvals) + " more approval(s)");
        return out;
    }

    public void review(String owner, String name, int number, CurrentUser user, NewReview request) {
        RepoAccess repo = guard.require(owner, name, user, Permission.READ);
        PullRequest pull = pulls.find(repo.id(), number, true);
        if (!"OPEN".equals(pull.status())) throw ApiException.conflict("This pull request is not open");
        if (pull.authorId().equals(user.id()) && !"COMMENTED".equals(request.state())) {
            throw ApiException.forbidden("You cannot approve or block your own pull request");
        }
        String head = git.compare(repo.storageKey(), pull.baseBranch(), pull.headBranch()).headSha();
        if (!head.equals(request.commitSha())) throw ApiException.conflict("New commits were pushed; reload before reviewing");
        pulls.insertReview(pull.id(), user, request, repo.permission().atLeast(Permission.WRITE));
        announce("PullRequestReviewed", repo, pull, user);
    }

    public void comment(String owner, String name, int number, CurrentUser user, NewComment request) {
        RepoAccess repo = guard.require(owner, name, user, Permission.READ);
        PullRequest pull = pulls.find(repo.id(), number, false);
        pulls.insertComment(pull.id(), user, request);
        announce("PullRequestCommented", repo, pull, user);
    }

    public void setState(String owner, String name, int number, CurrentUser user, String status) {
        RepoAccess repo = guard.require(owner, name, user, Permission.READ);
        PullRequest pull = pulls.find(repo.id(), number, true);
        if (!pull.authorId().equals(user.id()) && !repo.permission().atLeast(Permission.WRITE)) {
            throw ApiException.forbidden("Only the author or a maintainer can do this");
        }
        if ("MERGED".equals(pull.status())) throw ApiException.conflict("Merged pull requests cannot change");
        pulls.setStatus(pull.id(), status);
    }

    public String merge(String owner, String name, int number, CurrentUser user, MergeRequest request) {
        RepoAccess repo = guard.require(owner, name, user, Permission.WRITE);
        PullRequest pull = pulls.find(repo.id(), number, true); // row lock serialises concurrent merges
        if (!"OPEN".equals(pull.status())) throw ApiException.conflict("This pull request is not open");
        var comparison = git.compare(repo.storageKey(), pull.baseBranch(), pull.headBranch());
        if (!comparison.headSha().equals(request.expectedHead())) {
            throw ApiException.conflict("New commits were pushed; review them and retry");
        }
        var reviews = pulls.reviews(pull.id());
        var blockers = blockers(reviews, pull, comparison, requiredApprovals(repo, pull.baseBranch()),
                approvals(reviews, pull, comparison.headSha()));
        if (!blockers.isEmpty()) throw ApiException.conflict(String.join("; ", blockers));
        String sha = git.merge(repo.storageKey(), Map.of(
                "base", pull.baseBranch(), "head", pull.headBranch(), "expectedHead", request.expectedHead(),
                "message", "Merge pull request #" + pull.number() + ": " + pull.title(),
                "strategy", request.strategy() == null ? "merge" : request.strategy(), "authorName", user.username(),
                "repositoryId", repo.id().toString(), "repository", repo.fullName(), "isPrivate", repo.isPrivate(),
                "actorId", user.id().toString())).get("sha");
        pulls.markMerged(pull.id(), sha, user.username());
        announce("PullRequestMerged", repo, pull, user);
        return sha;
    }

    private void announce(String type, RepoAccess repo, PullRequest pull, CurrentUser actor) {
        var recipients = new LinkedHashSet<UUID>();
        recipients.add(repo.ownerId());
        recipients.add(pull.authorId());
        pulls.reviews(pull.id()).forEach(r -> recipients.add(r.reviewerId()));
        pulls.comments(pull.id()).forEach(c -> recipients.add(c.authorId()));
        recipients.remove(actor.id());
        outbox.add(DomainEvent.of(type, actor.id(), actor.username(), Map.of(
                "repositoryId", repo.id(), "repository", repo.fullName(), "private", repo.isPrivate(),
                "number", pull.number(), "title", pull.title(), "recipients", List.copyOf(recipients))));
    }
}
