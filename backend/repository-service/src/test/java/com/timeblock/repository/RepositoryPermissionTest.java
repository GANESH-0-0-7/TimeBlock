package com.timeblock.repository;

import static org.junit.jupiter.api.Assertions.*;

import com.timeblock.common.dto.Permission;
import com.timeblock.common.exception.ApiException;
import com.timeblock.common.security.CurrentUser;
import com.timeblock.repository.client.GitAdminClient;
import com.timeblock.repository.dto.RepoDtos;
import com.timeblock.repository.repository.RepoRelations;
import com.timeblock.repository.service.RepoService;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Repository queries and permission rules against a real PostgreSQL. Redis is deliberately absent. */
@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.rabbitmq.port=1", "spring.data.redis.port=1",
        "spring.rabbitmq.listener.simple.auto-startup=false", "TIMEBLOCK_DB_PASSWORD=unused",
        "TIMEBLOCK_JWT_SECRET=test-secret-test-secret-test-secret-1234", "TIMEBLOCK_INTERNAL_KEY=test-internal-key-test-internal-key"})
class RepositoryPermissionTest {
    static EmbeddedPostgres postgres;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws IOException {
        postgres = EmbeddedPostgres.start();
        registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
    }

    @AfterAll
    static void stop() throws IOException { postgres.close(); }

    @Autowired RepoService service;
    @Autowired RepoRelations relations;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean GitAdminClient git;

    @Test
    void privateRepositoriesAreVisibleOnlyWithPermission() {
        var owner = new CurrentUser(UUID.randomUUID(), "owner", List.of("USER"));
        var guest = new CurrentUser(UUID.randomUUID(), "guest", List.of("USER"));
        var created = service.create(owner, new RepoDtos.Create("secret", "hidden", true, false));

        assertThrows(ApiException.class, () -> service.get("owner", "secret", guest));
        assertThrows(ApiException.class, () -> service.get("owner", "secret", null));
        assertEquals(0, service.search(guest, "", "", false, 0).total());
        assertEquals(1, service.search(owner, "", "secr", true, 0).total());

        relations.grant(created.id(), guest.id(), Permission.READ, "team:" + UUID.randomUUID());
        assertEquals("READ", service.get("owner", "secret", guest).permission());
        relations.grant(created.id(), guest.id(), Permission.WRITE, "direct");
        assertEquals("WRITE", service.get("owner", "secret", guest).permission()); // highest grant wins
        assertThrows(ApiException.class, () -> service.delete("owner", "secret", guest));
        assertThrows(ApiException.class, () -> service.create(owner, new RepoDtos.Create("SECRET", null, false, false)));

        service.delete("owner", "secret", owner);
        assertEquals(2, jdbc.queryForObject("select count(*) from outbox_events", Integer.class)); // created + deleted
    }
}
