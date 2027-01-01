package com.timeblock.git;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

import com.timeblock.common.client.AuthClient;
import com.timeblock.common.client.RepositoryClient;
import com.timeblock.common.dto.BranchRule;
import com.timeblock.common.dto.Permission;
import com.timeblock.common.dto.RepoAccess;
import com.timeblock.git.service.RepositoryStorage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.TransportException;
import org.eclipse.jgit.transport.RemoteRefUpdate;
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Real Git transport over HTTP against the embedded server; only the other services are mocked. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "eureka.client.enabled=false", "spring.rabbitmq.port=1", "spring.rabbitmq.listener.simple.auto-startup=false",
        "TIMEBLOCK_JWT_SECRET=test-secret-test-secret-test-secret-1234", "TIMEBLOCK_INTERNAL_KEY=test-internal-key-test-internal-key"})
class GitSmartHttpTest {
    @TempDir static Path data;
    @TempDir Path work;
    @LocalServerPort int port;
    @Autowired RepositoryStorage storage;
    @MockitoBean RepositoryClient repositories;
    @MockitoBean AuthClient auth;

    @DynamicPropertySource
    static void dataDir(DynamicPropertyRegistry registry) {
        registry.add("timeblock.git.data-dir", () -> data.toString());
    }

    private static final UsernamePasswordCredentialsProvider WRITER = new UsernamePasswordCredentialsProvider("alice", "tbp_writer");
    private static final UsernamePasswordCredentialsProvider READER = new UsernamePasswordCredentialsProvider("alice", "tbp_reader");

    private String privateRepository(List<BranchRule> rules) throws IOException {
        String key = UUID.randomUUID().toString();
        storage.create(key, "main");
        UUID user = UUID.randomUUID();
        when(auth.verifyToken(new AuthClient.TokenCheck("alice", "tbp_writer")))
                .thenReturn(new AuthClient.TokenIdentity(user, "alice", List.of("repo:write")));
        when(auth.verifyToken(new AuthClient.TokenCheck("alice", "tbp_reader")))
                .thenReturn(new AuthClient.TokenIdentity(user, "alice", List.of("repo:read")));
        when(repositories.byName(eq("alice"), eq("demo"), any())).thenAnswer(call -> new RepoAccess(UUID.randomUUID(), user,
                "alice", "demo", key, true, "main", call.getArgument(2) == null ? Permission.NONE : Permission.ADMIN, rules));
        return "http://localhost:" + port + "/git/alice/demo.git";
    }

    private static void commit(Git git, String file, String content) throws Exception {
        Files.writeString(git.getRepository().getWorkTree().toPath().resolve(file), content);
        git.add().addFilepattern(file).call();
        git.commit().setMessage("add " + file).setAuthor("a", "a@example.test").setCommitter("a", "a@example.test").call();
    }

    private static RemoteRefUpdate push(Git git, boolean force) throws Exception {
        return git.push().setCredentialsProvider(WRITER).setForce(force).add("main").call().iterator().next()
                .getRemoteUpdates().iterator().next();
    }

    @Test
    void cloneRequiresCredentialsAndPushRequiresWriteScope() throws Exception {
        String url = privateRepository(List.of());
        assertThrows(TransportException.class, () -> Git.cloneRepository().setURI(url).setDirectory(work.resolve("anon").toFile()).call());
        try (Git git = Git.cloneRepository().setURI(url).setCredentialsProvider(WRITER).setDirectory(work.resolve("a").toFile()).call()) {
            git.getRepository().updateRef("HEAD").link("refs/heads/main");
            commit(git, "one.txt", "1");
            assertThrows(TransportException.class, () -> git.push().setCredentialsProvider(READER).add("main").call());
            assertEquals(RemoteRefUpdate.Status.OK, push(git, false).getStatus());
        }
        try (Git other = Git.cloneRepository().setURI(url).setCredentialsProvider(READER).setDirectory(work.resolve("b").toFile()).call()) {
            assertTrue(Files.exists(work.resolve("b/one.txt")));
        }
    }

    @Test
    void protectedBranchRejectsDirectUpdates() throws Exception {
        String url = privateRepository(List.of(new BranchRule("main", true, 1, false)));
        try (Git git = Git.cloneRepository().setURI(url).setCredentialsProvider(WRITER).setDirectory(work.resolve("c").toFile()).call()) {
            git.getRepository().updateRef("HEAD").link("refs/heads/main");
            commit(git, "one.txt", "1");
            assertEquals(RemoteRefUpdate.Status.OK, push(git, false).getStatus()); // creating the branch is allowed
            commit(git, "two.txt", "2");
            var rejected = push(git, false);
            assertEquals(RemoteRefUpdate.Status.REJECTED_OTHER_REASON, rejected.getStatus());
            assertTrue(rejected.getMessage().contains("pull request"));
        }
    }
}
