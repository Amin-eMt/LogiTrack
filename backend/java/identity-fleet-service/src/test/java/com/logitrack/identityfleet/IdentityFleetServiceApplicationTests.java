package com.logitrack.identityfleet;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Minimal smoke test: verifies the application context starts without
 * external infrastructure (Supabase, Keycloak, RabbitMQ).
 * <p>
 * Uses an embedded H2 database so JPA/Hibernate auto-configuration can
 * initialize without a remote PostgreSQL instance.
 */
@SpringBootTest
class IdentityFleetServiceApplicationTests {

    @DynamicPropertySource
    static void overrideDatasourceProperties(DynamicPropertyRegistry registry) {
        // Embedded H2 database for tests: no external infrastructure required.
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:logitrack-smoke;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;MODE=PostgreSQL;INIT=CREATE SCHEMA IF NOT EXISTS identity_fleet");
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "SET SCHEMA identity_fleet");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.flyway.enabled", () -> "false");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }

    @Test
    void contextLoads() {
        assertThat(true).isTrue();
    }
}
