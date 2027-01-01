package com.timeblock.auth;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import jakarta.servlet.http.Cookie;
import java.io.IOException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.rabbitmq.port=1",
        "spring.rabbitmq.listener.simple.auto-startup=false", "TIMEBLOCK_DB_PASSWORD=unused",
        "TIMEBLOCK_JWT_SECRET=test-secret-test-secret-test-secret-1234", "TIMEBLOCK_INTERNAL_KEY=test-internal-key-test-internal-key"})
@AutoConfigureMockMvc
class AuthFlowTest {
    static EmbeddedPostgres postgres;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws IOException {
        postgres = EmbeddedPostgres.start();
        registry.add("spring.datasource.url", () -> postgres.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
    }

    @AfterAll
    static void stop() throws IOException { postgres.close(); }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private MvcResult post(String url, String body, Cookie... cookies) throws Exception {
        var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url)
                .contentType(MediaType.APPLICATION_JSON).content(body);
        if (cookies.length > 0) request.cookie(cookies);
        return mvc.perform(request).andReturn();
    }

    @Test
    void registrationSessionRotationAndAccessTokens() throws Exception {
        String account = "{\"username\":\"Tester\",\"email\":\"t@example.test\",\"password\":\"correct-horse-battery\"}";
        var registered = post("/api/v1/auth/register", account);
        status().isCreated().match(registered);
        cookie().httpOnly("tb_refresh", true).match(registered);
        status().isConflict().match(post("/api/v1/auth/register", account));
        status().isBadRequest().match(post("/api/v1/auth/register", "{\"username\":\"x\",\"email\":\"no\",\"password\":\"short\"}"));
        status().isUnauthorized().match(post("/api/v1/auth/login", "{\"login\":\"tester\",\"password\":\"wrong-password\"}"));

        Cookie first = registered.getResponse().getCookie("tb_refresh");
        var rotated = post("/api/v1/auth/refresh", "", first);
        status().isOk().match(rotated);
        // Replaying the old token revokes the whole family, including the new one.
        status().isUnauthorized().match(post("/api/v1/auth/refresh", "", first));
        status().isUnauthorized().match(post("/api/v1/auth/refresh", "", rotated.getResponse().getCookie("tb_refresh")));

        String access = json.readTree(registered.getResponse().getContentAsString()).get("accessToken").asText();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access)).andExpect(jsonPath("$.username").value("tester"));
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer forged")).andExpect(status().isUnauthorized());

        var created = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/tokens")
                        .header("Authorization", "Bearer " + access).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"cli\",\"scopes\":[\"repo:read\"]}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.token", startsWith("tbp_"))).andReturn();
        var node = json.readTree(created.getResponse().getContentAsString());
        String check = "{\"username\":\"tester\",\"token\":\"" + node.get("token").asText() + "\"}";

        // Internal endpoints are closed without the service key, even to signed-in users.
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/internal/tokens/verify")
                .header("Authorization", "Bearer " + access).contentType(MediaType.APPLICATION_JSON).content(check))
                .andExpect(status().isForbidden());
        var verify = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/internal/tokens/verify")
                .header("X-Internal-Key", "test-internal-key-test-internal-key").contentType(MediaType.APPLICATION_JSON).content(check);
        mvc.perform(verify).andExpect(status().isOk()).andExpect(jsonPath("$.scopes[0]").value("repo:read"));
        mvc.perform(delete("/api/v1/auth/tokens/" + node.get("details").get("id").asText()).header("Authorization", "Bearer " + access))
                .andExpect(status().isNoContent());
        mvc.perform(verify).andExpect(status().isUnauthorized());
    }
}
