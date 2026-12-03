package com.dulo.adapter.persistence.jpa.user;

import com.dulo.adapter.persistence.jpa.shared.JdbcBackfill;
import com.dulo.domain.shared.SearchText;
import com.dulo.domain.user.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Computes the sort name and the search key of every user: see {@link User#sortName(String,
 * String)} and {@link SearchText}.
 */
public final class UserKeysBackfill extends JdbcBackfill {

    @Override
    protected String what() {
        return "the users' sort names and search keys";
    }

    @Override
    protected void fill(final Connection connection) throws SQLException {
        try (final PreparedStatement select =
                        connection.prepareStatement(
                                "SELECT id, display_name, email FROM dulo_user");
                final PreparedStatement update =
                        connection.prepareStatement(
                                "UPDATE dulo_user SET sort_name = ?, search_key = ? WHERE id = ?");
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
    }
}
