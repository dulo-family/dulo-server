package com.dulo.adapter.persistence.jpa;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mariadb.MariaDBContainer;

/** Upgrades a MariaDB database. The image is the one dulo-service's integration tests use. */
@Testcontainers
class MariaDbUpgradeIT extends AbstractUpgradeIT {

    @Container static final MariaDBContainer DB = new MariaDBContainer("mariadb:12.3");

    @Override
    Database database() {
        return Database.of(DB);
    }
}
