package com.propertymanagement.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Property Management Server.
 *
 * Spring Boot backend behind the Property Management UI. It exposes:
 *   - POST /api/auth/login    — validates credentials against PostgreSQL and
 *                               issues a short-lived JWT (HS256).
 *   - GET  /api/me            — echoes the identity decoded from the bearer
 *                               token (dashboard profile card).
 *   - GET  /api/properties    — protected property list (dashboard table).
 *   - GET  /api/health        — liveness probe.
 *
 * The schema is owned by db/schema.sql (Hibernate runs in "validate" mode);
 * sample rows come from db/data.sql.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class PropertyManagementServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(PropertyManagementServerApplication.class, args);
    }
}
