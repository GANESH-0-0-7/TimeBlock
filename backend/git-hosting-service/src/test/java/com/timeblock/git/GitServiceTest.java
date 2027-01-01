package com.timeblock.git;

import static org.junit.jupiter.api.Assertions.*;

import com.timeblock.common.dto.BranchRule;
import com.timeblock.common.exception.ApiException;
import com.timeblock.git.dto.GitDtos;
import com.timeblock.git.service.FileSystemStorage;
import com.timeblock.git.service.GitService;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.eclipse.jgit.lib.Repository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GitServiceTest {
    @TempDir Path dir;
    FileSystemStorage storage;
    final GitService git = new GitService();
    final String key = UUID.randomUUID().toString();

    @BeforeEach
    void setUp() throws Exception {
        storage = new FileSystemStorage(dir.toString());
        storage.create(key, "main");
        try (Repository repo = storage.open(key)) {
            git.writeFile(repo, "main", "README.md", "# demo\n", "Initial commit", "alice");
        }
    }

    private static GitDtos.Merge merge(String head) {
        return new GitDtos.Merge("main", head, null, "Merge " + head, "merge", "alice", null, null, false, null);
    }

    @Test
    void storesBrowsesAndComparesBranches() throws Exception {
        try (Repository repo = storage.open(key)) {
            assertTrue(repo.isBare());
            git.createBranch(repo, "feature/a", "main");
            git.writeFile(repo, "feature/a", "src/App.java", "class App {}\n", "Add app", "alice");
            assertEquals(List.of("src", "README.md"), git.tree(repo, "feature/a", "").entries().stream().map(GitDtos.Entry::name).toList());
            assertEquals("class App {}\n", git.blob(repo, "feature/a", "src/App.java").content());
            var comparison = git.compare(repo, "main", "feature/a");
            assertEquals(1, comparison.ahead());
            assertEquals(0, comparison.behind());
            assertTrue(comparison.mergeable());
            assertEquals("src/App.java", comparison.files().get(0).path());
            git.merge(repo, merge("feature/a"));
            assertEquals(2, git.log(repo, "main", "", 0, 10).get(0).parents().size());
            assertThrows(ApiException.class, () -> git.merge(repo, merge("feature/a")));
        }
    }

    @Test
    void reportsConflictsAndRefusesToMerge() throws Exception {
        try (Repository repo = storage.open(key)) {
            git.createBranch(repo, "other", "main");
            git.writeFile(repo, "other", "README.md", "# other\n", "other", "bob");
            git.writeFile(repo, "main", "README.md", "# main\n", "main", "alice");
            var comparison = git.compare(repo, "main", "other");
            assertFalse(comparison.mergeable());
            assertEquals(List.of("README.md"), comparison.conflicts());
            String before = git.branchTip(repo, "main").name();
            assertThrows(ApiException.class, () -> git.merge(repo, merge("other")));
            assertEquals(before, git.branchTip(repo, "main").name());
        }
    }

    @Test
    void managesTagsAndProtectsBranches() throws Exception {
        try (Repository repo = storage.open(key)) {
            git.createTag(repo, new GitDtos.CreateTag("v1", "main", "first"), "alice");
            assertEquals("v1", git.tags(repo).get(0).name());
            git.deleteTag(repo, "v1");
            assertTrue(git.tags(repo).isEmpty());
            git.createBranch(repo, "release/1", "main");
            var rules = List.of(new BranchRule("release/*", true, 1, false));
            assertThrows(ApiException.class, () -> git.deleteBranch(repo, "release/1", "main", rules));
            assertThrows(ApiException.class, () -> git.deleteBranch(repo, "main", "main", List.of()));
            git.deleteBranch(repo, "release/1", "main", List.of());
        }
    }

    @Test
    void rejectsTraversalAndUnsafeInput() throws Exception {
        assertThrows(ApiException.class, () -> storage.open("../../etc"));
        assertThrows(ApiException.class, () -> storage.delete(".."));
        try (Repository repo = storage.open(key)) {
            for (String path : List.of("../x", "a/../../x", ".git/config", "/abs", "a\\b")) {
                assertThrows(ApiException.class, () -> git.writeFile(repo, "main", path, "x", "m", "a"), path);
            }
            assertThrows(ApiException.class, () -> git.resolve(repo, "main~1"));
            assertThrows(ApiException.class, () -> git.createBranch(repo, "bad..name", "main"));
        }
    }

    @Test
    void persistsForksAndDeletes() throws Exception {
        String fork = UUID.randomUUID().toString();
        new FileSystemStorage(dir.toString()).fork(key, fork);
        try (Repository repo = storage.open(fork)) {
            assertEquals("# demo\n", git.blob(repo, "main", "README.md").content());
            assertTrue(repo.getConfig().getSubsections("remote").isEmpty());
        }
        storage.delete(fork);
        assertThrows(ApiException.class, () -> storage.open(fork));
        storage.delete(fork); // idempotent
    }
}
