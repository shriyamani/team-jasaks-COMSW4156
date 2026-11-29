package com.jasaks.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Starts a real PostgreSQL in Docker for external integration tests and
 * points Spring's datasource at it.
 *
 * Use with @Import(PostgresContainerConfig.class) on a
 * @SpringBootTest. @ServiceConnection replaces the H2 URL
 * from src/test/resources/application.properties with the
 * container's. Needs Docker running locally; GitHub's Ubuntu runners have it.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresContainerConfig {

    /**
     * The same major version as production should use.
     *
     * @return the container, started once per Spring test context
     */
    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:16-alpine");
    }
}
