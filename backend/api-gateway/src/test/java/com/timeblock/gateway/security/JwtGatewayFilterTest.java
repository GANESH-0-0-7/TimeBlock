package com.timeblock.gateway.security;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

class JwtGatewayFilterTest {
    final JwtGatewayFilter filter = new JwtGatewayFilter("test-secret-test-secret-test-secret-1234");

    private HttpStatus run(String path, String authorization) {
        var request = MockServerHttpRequest.get(path);
        if (authorization != null) request.header("Authorization", authorization);
        var exchange = MockServerWebExchange.from(request.build());
        var passed = new AtomicBoolean();
        filter.filter(exchange, e -> Mono.fromRunnable(() -> passed.set(true))).block();
        return passed.get() ? HttpStatus.OK : (HttpStatus) exchange.getResponse().getStatusCode();
    }

    @Test
    void blocksInternalPathsAndBadTokens() {
        assertEquals(HttpStatus.NOT_FOUND, run("/internal/users", null));
        assertEquals(HttpStatus.UNAUTHORIZED, run("/api/v1/repos", "Bearer nonsense"));
        assertEquals(HttpStatus.OK, run("/api/v1/auth/refresh", "Bearer nonsense"));
        assertEquals(HttpStatus.OK, run("/a/b.git/info/refs", "Basic abc"));
    }
}
