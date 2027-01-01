package com.timeblock.collaboration.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.timeblock.collaboration.client.GitMergeClient;
import com.timeblock.collaboration.dto.CollabDtos.*;
import com.timeblock.collaboration.repository.PullRequestRepository;
import com.timeblock.common.dto.BranchRule;
import com.timeblock.common.dto.Permission;
import com.timeblock.common.dto.RepoAccess;
import com.timeblock.common.event.Outbox;
import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PullRequestServiceTest {
    final PullRequestRepository pulls = mock(PullRequestRepository.class);
    final RepoGuard guard = mock(RepoGuard.class);
    final GitMergeClient git = mock(GitMergeClient.class);
    final PullRequestService service = new PullRequestService(pulls, guard, git, mock(Outbox.class));
    final UUID author = UUID.randomUUID();
    final PullRequest pull = new PullRequest(UUID.randomUUID(), UUID.randomUUID(), "a/r", 1, "t", null, author, "a", "main",
            "f", "OPEN", null, null, null, null);

    private static Review review(UUID who, String state, String sha, boolean authoritative) {
        return new Review(UUID.randomUUID(), who, "r", state, null, sha, authoritative, null);
    }

    @Test
    void onlyCurrentAuthorisedApprovalsCount() {
        UUID reviewer = UUID.randomUUID();
        var reviews = List.of(review(reviewer, "APPROVED", "old", true), review(author, "APPROVED", "new", true),
                review(UUID.randomUUID(), "APPROVED", "new", false));
        assertEquals(0, PullRequestService.approvals(reviews, pull, "new"));
        assertEquals(1, PullRequestService.approvals(reviews, pull, "old"));
    }

    @Test
    void requestedChangesBlockUntilSuperseded() {
        UUID reviewer = UUID.randomUUID();
        var clean = new Comparison("b", "h", "m", 1, 0, true, List.of(), List.of(), List.of());
        var blocked = List.of(review(reviewer, "CHANGES_REQUESTED", "h", true), review(reviewer, "COMMENTED", "h", true));
        assertEquals(1, PullRequestService.blockers(blocked, pull, clean, 0, 0).size());
        var resolved = List.of(blocked.get(0), review(reviewer, "APPROVED", "h", true));
        assertTrue(PullRequestService.blockers(resolved, pull, clean, 1, 1).isEmpty());
    }

    @Test
    void mergeIsRefusedWithoutRequiredApproval() {
        var user = new CurrentUser(UUID.randomUUID(), "m", List.of("USER"));
        when(guard.require("a", "r", user, Permission.WRITE)).thenReturn(new RepoAccess(pull.repositoryId(), author, "a", "r", "k",
                false, "main", Permission.WRITE, List.of(new BranchRule("main", true, 1, false))));
        when(pulls.find(pull.repositoryId(), 1, true)).thenReturn(pull);
        when(git.compare("k", "main", "f")).thenReturn(new Comparison("b", "h", "m", 1, 0, true, List.of(), List.of(), List.of()));
        when(pulls.reviews(pull.id())).thenReturn(List.of());
        assertThrows(ApiException.class, () -> service.merge("a", "r", 1, user, new MergeRequest("merge", "h")));
        verify(git, never()).merge(anyString(), any());
    }
}
