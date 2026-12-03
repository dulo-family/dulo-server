package com.dulo.adapter.persistence.jpa.shared;

import liquibase.change.custom.CustomTaskChange;
import liquibase.database.Database;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.CustomChangeException;
import liquibase.exception.ValidationErrors;
import liquibase.resource.ResourceAccessor;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * A Liquibase {@code customChange} that computes stored values in Java, which SQL can't do the same
 * way on every database, such as folded names. Changesets run one when its columns are added, and
 * again whenever the rules behind the values change.
 */
public abstract class JdbcBackfill implements CustomTaskChange {

    @Override
    public final void execute(final Database database) throws CustomChangeException {
        if (!(database.getConnection() instanceof final JdbcConnection jdbc)) {
            throw new CustomChangeException("Needs a JDBC connection");
        }
        try {
            this.fill(jdbc.getUnderlyingConnection());
        } catch (final SQLException e) {
            throw new CustomChangeException("Could not compute " + this.what(), e);
        }
    }

    @Override
    public final String getConfirmationMessage() {
        return "Computed " + this.what();
    }

    @Override
    public final void setUp() {
        // Nothing to set up.
    }

    @Override
    public final void setFileOpener(final ResourceAccessor resourceAccessor) {
        // Reads no files.
    }

    @Override
    public final ValidationErrors validate(final Database database) {
        return new ValidationErrors();
    }

    /** What the backfill computes, such as {@code the users' search keys}, for the log. */
    protected abstract String what();

    /** Reads the rows and writes the computed values, in Liquibase's transaction. */
    protected abstract void fill(Connection connection) throws SQLException;
}
