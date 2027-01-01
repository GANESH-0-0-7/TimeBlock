package com.timeblock.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.timeblock.common.event.DomainEvent;
import com.timeblock.common.event.EventInbox;
import com.timeblock.common.event.Outbox;
import com.timeblock.common.exception.GlobalExceptionHandler;
import com.timeblock.common.security.HttpSecurityExtension;
import com.timeblock.common.security.JwtService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.data.redis.core.StringRedisTemplate;
import com.timeblock.common.security.SecurityProperties;
import com.timeblock.common.security.TokenAuthenticationFilter;
import feign.RequestInterceptor;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@AutoConfiguration
@EnableConfigurationProperties(SecurityProperties.class)
@EnableFeignClients(basePackages = "com.timeblock.common.client")
@EnableScheduling
@Import(GlobalExceptionHandler.class)
public class CommonAutoConfiguration {

    @Bean
    JwtService jwtService(SecurityProperties props) { return new JwtService(props.getJwtSecret()); }

    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }

    /** Prevents Spring Boot from generating a default in-memory user. */
    @Bean
    UserDetailsService noUsers() {
        return name -> { throw new org.springframework.security.core.userdetails.UsernameNotFoundException(name); };
    }

    @Bean
    @ConditionalOnMissingBean
    SecurityFilterChain apiSecurity(HttpSecurity http, JwtService jwt, SecurityProperties props,
            ObjectProvider<HttpSecurityExtension> extensions) throws Exception {
        for (HttpSecurityExtension extension : extensions) extension.apply(http);
        return http
                .csrf(c -> c.disable()) // stateless bearer-token API, no cookies
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new TokenAuthenticationFilter(jwt, props.getInternalKey()),
                        UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(e -> e.authenticationEntryPoint((req, res, ex) -> {
                    res.setStatus(401);
                    res.setContentType("application/json");
                    res.getWriter().write("{\"status\":401,\"message\":\"Authentication required\"}");
                }))
                .authorizeHttpRequests(a -> {
                    a.dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ASYNC).permitAll();
                    a.requestMatchers("/actuator/health/**", "/error").permitAll();
                    a.requestMatchers("/internal/**").hasRole("INTERNAL");
                    if (!props.getPublicAny().isEmpty()) a.requestMatchers(props.getPublicAny().toArray(String[]::new)).permitAll();
                    if (!props.getPublicGet().isEmpty()) a.requestMatchers(HttpMethod.GET, props.getPublicGet().toArray(String[]::new)).permitAll();
                    a.anyRequest().hasRole("USER");
                })
                .build();
    }

    @Bean
    RequestInterceptor internalKeyInterceptor(SecurityProperties props) {
        return template -> template.header(TokenAuthenticationFilter.INTERNAL_HEADER, props.getInternalKey());
    }

    @Bean
    MessageConverter eventConverter(ObjectMapper json) { return new Jackson2JsonMessageConverter(json); }

    @Bean
    TopicExchange eventExchange() { return new TopicExchange(DomainEvent.EXCHANGE, true, false); }

    @Configuration
    @ConditionalOnProperty("spring.datasource.url")
    static class DatabaseEvents {
        @Bean
        Outbox outbox(JdbcTemplate jdbc, RabbitTemplate rabbit, ObjectMapper json) { return new Outbox(jdbc, rabbit, json); }

        @Bean
        EventInbox eventInbox(JdbcTemplate jdbc) { return new EventInbox(jdbc); }
    }

    @Configuration
    @ConditionalOnClass(StringRedisTemplate.class)
    static class Caching {
        @Bean
        JsonCache jsonCache(StringRedisTemplate redis, ObjectMapper json) { return new JsonCache(redis, json); }
    }
}
