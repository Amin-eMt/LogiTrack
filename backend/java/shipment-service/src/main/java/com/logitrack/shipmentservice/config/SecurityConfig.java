package com.logitrack.shipmentservice.config;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
     * Secured chain (Keycloak present): every endpoint except health/OpenAPI requires a
     * valid JWT. The JwtDecoder comes from Spring Boot auto-configuration
     * (issuer-uri / jwk-set-uri); when {@code spring.security.oauth2.resourceserver.jwt.audiences}
     * is set, the token's audience is validated too — closing the "any valid token from
     * any realm is accepted" gap. The internal Tracking read additionally requires
     * its dedicated realm role.
     */
    @Bean
    @ConditionalOnProperty(prefix = "security.oauth2", name = "enabled", havingValue = "true")
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/actuator/info", "/v3/api-docs/**", "/swagger-ui/**").permitAll()
                .requestMatchers("/internal/shipments/*/assignment").hasRole("TRACKING-SERVICE")
                .requestMatchers("/internal/**").denyAll()
                .requestMatchers(HttpMethod.GET, "/api/shipments/missions").hasAnyRole("CARRIER", "TRANSPORTEUR")
                .requestMatchers(HttpMethod.POST, "/api/shipments/requests").hasRole("CLIENT")
                .requestMatchers(HttpMethod.POST, "/api/shipments/requests/*/offers").hasAnyRole("CARRIER", "TRANSPORTEUR")
                .requestMatchers(HttpMethod.POST, "/api/shipments/offers/*/accept").hasRole("CLIENT")
                .requestMatchers(HttpMethod.POST, "/api/shipments/offers/*/reject").hasRole("CLIENT")
                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt
                    .jwtAuthenticationConverter(jwtAuthenticationConverter())
                )
            );

        return http.build();
    }

    @Bean
    @ConditionalOnProperty(prefix = "security.oauth2", name = "enabled", havingValue = "false", matchIfMissing = true)
    public SecurityFilterChain openFilterChain(HttpSecurity http) throws Exception {
        http
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/internal/**").denyAll()
                .anyRequest().permitAll());

        return http.build();
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
            if (realmAccess == null || realmAccess.isEmpty()) {
                return List.of();
            }

            @SuppressWarnings("unchecked")
            Collection<String> roles = (Collection<String>) realmAccess.getOrDefault("roles", List.of());
            return roles.stream()
                    .map(role -> "ROLE_" + role.toUpperCase())
                    .map(SimpleGrantedAuthority::new)
                    .collect(Collectors.toList());
        });
        return converter;
    }
}
