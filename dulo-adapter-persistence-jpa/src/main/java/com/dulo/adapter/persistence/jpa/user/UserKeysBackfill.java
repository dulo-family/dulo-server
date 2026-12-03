package com.dulo.adapter.persistence.jpa.user;

import com.dulo.domain.shared.SearchText;
import com.dulo.domain.user.User;

import liquibase.change.custom.CustomTaskChange;
import liquibase.database.Database;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.CustomChangeException;
import liquibase.exception.ValidationErrors;
import liquibase.resource.ResourceAccessor;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Computes the sort name and the search key of every user, which SQL can't do the same way on every
 * database: see {@link User#sortName(String, String)} and {@link SearchText}. Changesets run it
 * when the columns are added, and again whenever those rules change.
 */
public final class UserKeysBackfill implements CustomTaskChange {

    @Override
    public void execute(final Database database) throws CustomChangeException {
        if (!(database.getConnection() instanceof final JdbcConnection jdbc)) {
            throw new CustomChangeException("Needs a JDBC connection");
        }
        try {
            final Connection connection = jdbc.getUnderlyingConnection();
            try (final PreparedStatement select =
                            connection.prepareStatement(
                                    "SELECT id, display_name, email FROM dulo_user");
                    final PreparedStatement update =
                            connection.prepareStatement(
                                    "UPDATE dulo_user SET sort_name = ?, search_key = ?"
                                            + " WHERE id = ?");
                    final ResultSet users = select.executeQuery()) {
                while (users.next()) {
                    final String displayName = users.getString("display_name");
                    final String email = users.getString("email");
                    update.setString(1, User.sortName(displayName, email));
                    update.setString(2, SearchText.key(displayName, email));
                    update.setString(3, users.getString("id"));
                    update.addBatch();
                }
                update.executeBatch();
            }
        } catch (final SQLException e) {
            throw new CustomChangeException("Could not compute the users' sort and search keys", e);
        }
    }

    @Override
    public String getConfirmationMessage() {
        return "Computed the users' sort names and search keys";
    }

    @Override
    public void setUp() {
        // Nothing to set up.
    }

    @Override
    public void setFileOpener(final ResourceAccessor resourceAccessor) {
        // Reads no files.
    }

    @Override
    public ValidationErrors validate(final Database database) {
        return new ValidationErrors();
    }
}
