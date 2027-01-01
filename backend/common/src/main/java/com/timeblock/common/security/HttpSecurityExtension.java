package com.timeblock.common.security;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;

/** Lets a service add to the shared filter chain (for example OAuth2 login). */
public interface HttpSecurityExtension {
    void apply(HttpSecurity http) throws Exception;
}
