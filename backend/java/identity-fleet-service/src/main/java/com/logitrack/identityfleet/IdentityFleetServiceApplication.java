package com.logitrack.identityfleet;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the Identity &amp; Fleet microservice.
 * <p>
 * This service owns: application user profiles, carriers, drivers, vehicles,
 * availability and resource reservations.
 * <p>
 * OAuth2 Resource Server auto-configuration is excluded via
 * {@code spring.autoconfigure.exclude} in {@code application.yml} so the
 * service starts and is testable without Keycloak. It is re-activated
 * manually when {@code security.oauth2.enabled=true}.
 */
@SpringBootApplication
public class IdentityFleetServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(IdentityFleetServiceApplication.class, args);
    }
}
