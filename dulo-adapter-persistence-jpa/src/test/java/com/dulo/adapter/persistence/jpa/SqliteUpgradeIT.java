package com.dulo.adapter.persistence.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.file.Path;

import javax.sql.DataSource;

/** Upgrades a SQLite database. */
class SqliteUpgradeIT extends AbstractUpgradeIT {

    @TempDir static Path dataDir;

    @Override
    Database database() {
        return new Database("jdbc:sqlite:" + dataDir.resolve("dulo.db"), "", "");
    }

    /**
     * SQLite checks foreign keys only on writes, and Liquibase changes a table by copying it. So
     * nothing else notices a row whose reference a migration broke.
     */
    @Test
    void keepsReferencesAndIntegrity() {
        final JdbcTemplate jdbc = new JdbcTemplate(this.bean(DataSource.class));

        assertThat(jdbc.queryForList("PRAGMA foreign_key_check")).isEmpty();
        assertThat(jdbc.queryForList("PRAGMA integrity_check", String.class)).containsExactly("ok");
    }
}
