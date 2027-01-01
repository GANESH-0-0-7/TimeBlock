package com.timeblock.auth.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("timeblock.auth")
public record AuthProperties(Duration accessTtl, Duration refreshTtl, boolean requireVerifiedEmail,
                             boolean logMailLinks, String mailFrom, String frontendUrl, boolean secureCookie) {}
