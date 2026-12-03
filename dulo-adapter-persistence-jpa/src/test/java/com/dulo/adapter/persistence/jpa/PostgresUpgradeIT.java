package com.dulo.adapter.persistence.jpa;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;

/** Upgrades a PostgreSQL database. The image is the one dulo-service's integration tests use. */
@Testcontainers
class PostgresUpgradeIT extends AbstractUpgradeIT {

    @Container static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:18-alpine");

    @Override
    Database database() {
        return Database.of(DB);
    }

    @Override
    List<String> releasedDataOfThisDatabase() {
        return List.of("db/upgrade/released-postgresql.sql");
    }
}
