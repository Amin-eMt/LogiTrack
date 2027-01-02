package com.logitrack.identityfleet.security;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Security configuration for OAuth2 Resource Server (JWT) with Keycloak.
 * <p>
 * Two mutually exclusive filter chains selected via {@code security.oauth2.enabled}:
 * <ul>
 *   <li>{@code true}  — OAuth2 Resource Server (Keycloak JWT required). The
 *       {@link org.springframework.security.oauth2.jwt.JwtDecoder} is provided
 *       by Spring Boot auto-configuration from {@code spring.security.oauth2.resourceserver.jwt}
 *       (issuer-uri / jwk-set-uri), validating the signature and the issuer; when
 *       {@code spring.security.oauth2.resourceserver.jwt.audiences} is set it
 *       also validates the audience.</li>
 *   <li>{@code false} / absent — permissive fallback: every request allowed,
 *       so the service starts and is testable without Keycloak.</li>
 * </ul>
 *
 * <p>Reservation endpoints require the shipment-service client and the
 * tracking-service realm role. Fleet mutations require administrator or carrier
 * privileges and ownership checks.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
     * Secured chain: bearer token (JWT) required on every endpoint except health/OpenAPI.
     * Active only when {@code security.oauth2.enabled=true} (Keycloak present).
     */
    @Bean
    @ConditionalOnProperty(prefix = "security.oauth2", name = "enabled", havingValue = "true")
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            // Stateless API: no HTTP session
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> auth
                // Health and OpenAPI accessible without authentication (dev)
                .requestMatchers("/actuator/health", "/actuator/info", "/v3/api-docs/**", "/swagger-ui/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/registrations").permitAll()
                .requestMatchers("/api/admin/carrier-registrations", "/api/admin/carrier-registrations/**")
                    .access((authentication, context) -> {
                        var principal = authentication.get();
                        boolean allowed = principal instanceof JwtAuthenticationToken jwt
                            && jwt.getToken().getAudience().contains("logitrack-identity-fleet-api")
                            && principal.getAuthorities().stream().anyMatch(a ->
                                a.getAuthority().equals("ROLE_ADMIN") || a.getAuthority().equals("ROLE_ADMINISTRATEUR"));
                        return new AuthorizationDecision(allowed);
                    })
                .requestMatchers("/api/reservations", "/api/reservations/**").access((authentication, context) -> {
                    var principal = authentication.get();
                    boolean allowed = principal instanceof JwtAuthenticationToken jwt
                            && "shipment-service".equals(jwt.getToken().getClaimAsString("azp"))
                            && principal.getAuthorities().stream()
                                .anyMatch(a -> a.getAuthority().equals("ROLE_TRACKING-SERVICE"));
                    return new AuthorizationDecision(allowed);
                })
                .requestMatchers("/api/transporteurs/onboarding")
                    .hasAnyRole("TRANSPORTEUR", "CARRIER")
                .requestMatchers(HttpMethod.GET, "/api/utilisateurs/me")
                    .hasAnyRole("CLIENT", "EXPEDITEUR", "TRANSPORTEUR", "CARRIER", "ADMIN", "ADMINISTRATEUR")
                .requestMatchers(HttpMethod.PUT, "/api/utilisateurs/me")
                    .hasAnyRole("CLIENT", "EXPEDITEUR", "TRANSPORTEUR", "CARRIER", "ADMIN", "ADMINISTRATEUR")
                .requestMatchers(HttpMethod.POST, "/api/utilisateurs", "/api/transporteurs")
                    .hasAnyRole("ADMIN", "ADMINISTRATEUR")
                .requestMatchers(HttpMethod.PUT, "/api/utilisateurs/**", "/api/transporteurs/**")
                    .hasAnyRole("ADMIN", "ADMINISTRATEUR")
                .requestMatchers(HttpMethod.DELETE, "/api/utilisateurs/**", "/api/transporteurs/**")
                    .hasAnyRole("ADMIN", "ADMINISTRATEUR")
                .requestMatchers(HttpMethod.POST, "/api/chauffeurs", "/api/vehicules")
                    .hasAnyRole("ADMIN", "ADMINISTRATEUR", "TRANSPORTEUR", "CARRIER")
                .requestMatchers(HttpMethod.PATCH, "/api/chauffeurs/**", "/api/vehicules/**")
                    .hasAnyRole("ADMIN", "ADMINISTRATEUR", "TRANSPORTEUR", "CARRIER")
                .requestMatchers(HttpMethod.DELETE, "/api/chauffeurs/**", "/api/vehicules/**")
                    .hasAnyRole("ADMIN", "ADMINISTRATEUR", "TRANSPORTEUR", "CARRIER")
                // The rest requires a valid JWT (signature + issuer, and audience when configured).
                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt
                    // Authentication via Keycloak JWT. The JwtDecoder bean comes from
                    // Spring Boot auto-configuration (issuer-uri / jwk-set-uri / audiences).
                    .jwtAuthenticationConverter(jwtAuthenticationConverter())
                )
            );

        return http.build();
    }

    /**
     * Permissive fallback chain: every request is allowed.
     * Active when {@code security.oauth2.enabled} is absent or {@code false},
     * so the service starts and is testable without Keycloak.
     */
    @Bean
    @ConditionalOnProperty(prefix = "security.oauth2", name = "enabled", havingValue = "false", matchIfMissing = true)
    public SecurityFilterChain openFilterChain(HttpSecurity http) throws Exception {
        http
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/admin/carrier-registrations", "/api/admin/carrier-registrations/**").denyAll()
                .anyRequest().permitAll());

        return http.build();
    }

    /**
     * Converter that extracts Keycloak realm roles from the JWT claim
     * "realm_access.roles" and prefixes them with "ROLE_".
     * Only used when OAuth2 is enabled.
     */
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
