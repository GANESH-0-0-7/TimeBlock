package com.timeblock.gateway.config;

import java.net.InetSocketAddress;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

@Configuration
public class RateLimitConfig {
    /** Keyed on the socket address; forwarded headers are client-controlled and therefore ignored. */
    @Bean
    KeyResolver ipKeyResolver() {
        return exchange -> {
            InetSocketAddress address = exchange.getRequest().getRemoteAddress();
            return Mono.just(address == null ? "unknown" : address.getAddress().getHostAddress());
        };
    }
}
