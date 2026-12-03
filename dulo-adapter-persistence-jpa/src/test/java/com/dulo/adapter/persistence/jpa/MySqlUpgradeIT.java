package com.dulo.adapter.persistence.jpa;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Upgrades a MySQL database. The image is the one dulo-service's integration tests use. */
@Testcontainers
class MySqlUpgradeIT extends AbstractUpgradeIT {

    @Container static final MySQLContainer DB = new MySQLContainer("mysql:9.7");

    @Override
    Database database() {
        return Database.of(DB);
    }
}
