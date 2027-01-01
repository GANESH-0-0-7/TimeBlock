package com.timeblock.auth.config;

import com.timeblock.auth.entity.OneTimeToken.Purpose;
import com.timeblock.auth.entity.User;
import com.timeblock.auth.repository.UserRepository;
import com.timeblock.auth.service.AuthService;
import com.timeblock.common.security.HttpSecurityExtension;
import java.time.Duration;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.core.user.OAuth2User;

/** Enabled with the "oauth" profile once provider credentials are set. */
@Configuration
@Profile("oauth")
public class OAuthConfig {
    @Bean
    HttpSecurityExtension oauthLogin(UserRepository users, AuthService auth, AuthProperties props) {
        return http -> http.oauth2Login(login -> login.successHandler((request, response, authentication) -> {
            OAuth2User profile = (OAuth2User) authentication.getPrincipal();
            String email = profile.getAttribute("email");
            // Only accept an address the provider says is verified, otherwise accounts could be hijacked.
            if (email == null || Boolean.FALSE.equals(profile.<Boolean>getAttribute("email_verified"))) {
                response.sendRedirect(props.frontendUrl() + "/login?error=oauth-email");
                return;
            }
            User existing = users.findByEmailIgnoreCase(email).orElse(null);
            if (existing != null && !existing.isEmailVerified()) {
                response.sendRedirect(props.frontendUrl() + "/login?error=oauth-unverified");
                return;
            }
            User user = existing != null ? existing
                    : auth.createUser("dev-" + UUID.randomUUID().toString().substring(0, 8), email.toLowerCase(), null, true);
            String code = auth.oneTime(user.getId(), Purpose.OAUTH, Duration.ofMinutes(2));
            response.sendRedirect(props.frontendUrl() + "/oauth?code=" + code);
        }));
    }
}
