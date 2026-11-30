package com.ducami.template.infra.security.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Baseline policy. JWT issuing/validation is intentionally NOT decided yet (spec pending), so for
 * now every request is permitted and the service is stateless. When the auth policy is fixed:
 * replace {@code anyRequest().permitAll()} with {@code authenticated()} and enable {@code
 * oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()))} (the starter is already on the
 * classpath), configuring the issuer/JWK URI through environment variables.
 */
@Configuration
@EnableWebSecurity
class SecurityConfig {

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    return http.csrf(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers("/actuator/health/**", "/actuator/info")
                    .permitAll()
                    .anyRequest()
                    .permitAll()) // TODO(auth): authenticated() once JWT policy is decided
        .build();
  }
}
