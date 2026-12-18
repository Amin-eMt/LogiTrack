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
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:logitrack;DB_CLOSE_DELAY=-1");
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