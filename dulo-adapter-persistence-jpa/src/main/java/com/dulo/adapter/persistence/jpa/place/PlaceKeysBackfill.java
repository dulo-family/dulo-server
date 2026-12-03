package com.dulo.adapter.persistence.jpa.place;

import com.dulo.adapter.persistence.jpa.shared.JdbcBackfill;
import com.dulo.domain.shared.SearchText;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Computes the sort name and the search key of every place: see {@link
 * com.dulo.domain.place.Place#sortName()} and {@link com.dulo.domain.place.Place#searchKey()}.
 */
public final class PlaceKeysBackfill extends JdbcBackfill {

    @Override
    protected String what() {
        return "the places' sort names and search keys";
    }

    @Override
    protected void fill(final Connection connection) throws SQLException {
        try (final PreparedStatement select =
                        connection.prepareStatement("SELECT id, name FROM place");
                final PreparedStatement update =
                        connection.prepareStatement(
                                "UPDATE place SET sort_name = ?, search_key = ? WHERE id = ?");
                final ResultSet places = select.executeQuery()) {
            while (places.next()) {
                final String name = places.getString("name");
                update.setString(1, SearchText.sortable(name));
                update.setString(2, SearchText.key(name));
                update.setString(3, places.getString("id"));
                update.addBatch();
            }
            update.executeBatch();
        }
    }
}
