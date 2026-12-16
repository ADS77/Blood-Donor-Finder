package com.bd.blooddonorfinder.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs every migration. Needs a disposable database named by
 * TEST_MIGRATION_DB_URL (empty, or a copy of an existing one), TEST_DB_USER and
 * TEST_DB_PASSWORD.
 */
@EnabledIfEnvironmentVariable(named = "TEST_MIGRATION_DB_URL", matches = "jdbc:postgresql:.+")
class DatabaseMigrationTest {

    @Test
    void migrations_runToTheEndAndOnlyOnce() throws IOException {
        Flyway flyway = Flyway.configure()
                .dataSource(System.getenv("TEST_MIGRATION_DB_URL"), System.getenv("TEST_DB_USER"),
                        System.getenv("TEST_DB_PASSWORD"))
                .locations("classpath:/db/migration")
                .baselineOnMigrate(true)
                .ignoreMigrationPatterns(configuredPatterns())
                .load();

        assertTrue(flyway.migrate().success);
        assertEquals(0, flyway.migrate().migrationsExecuted);
    }

    private static String[] configuredPatterns() throws IOException {
        Properties properties = new Properties();
        try (InputStream file = DatabaseMigrationTest.class.getResourceAsStream("/application.properties")) {
            properties.load(file);
        }
        return properties.getProperty("spring.flyway.ignore-migration-patterns").split(",");
    }
}
