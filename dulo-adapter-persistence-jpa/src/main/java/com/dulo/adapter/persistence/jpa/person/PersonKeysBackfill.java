package com.dulo.adapter.persistence.jpa.person;

import com.dulo.adapter.persistence.jpa.shared.JdbcBackfill;
import com.dulo.domain.person.NameType;
import com.dulo.domain.person.Person;
import com.dulo.domain.person.PersonName;
import com.dulo.domain.person.PersonSort;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Computes the search text of every name ({@link PersonName#searchText()}) and the sort names of
 * every person with a name ({@link Person#sortName(PersonSort, PersonName)}). People without a name
 * keep their empty sort names.
 */
public final class PersonKeysBackfill extends JdbcBackfill {

    @Override
    protected String what() {
        return "the people's sort names and the search texts of their names";
    }

    @Override
    protected void fill(final Connection connection) throws SQLException {
        try (final PreparedStatement select =
                        connection.prepareStatement(
                                "SELECT person_id, position, type, given, surname, prefix, suffix,"
                                        + " nickname FROM person_name ORDER BY person_id, position");
                final PreparedStatement updateName =
                        connection.prepareStatement(
                                "UPDATE person_name SET search_text = ?"
                                        + " WHERE person_id = ? AND position = ?");
                final PreparedStatement updatePerson =
                        connection.prepareStatement(
                                "UPDATE person SET sort_name = ?, surname_sort_name = ?"
                                        + " WHERE id = ?");
                final ResultSet names = select.executeQuery()) {
            String previousPerson = "";
            while (names.next()) {
                final String personId = names.getString("person_id");
                final PersonName name =
                        new PersonName(
                                NameType.fromKey(names.getString("type")).orElseThrow(),
                                names.getString("given"),
                                names.getString("surname"),
                                names.getString("prefix"),
                                names.getString("suffix"),
                                names.getString("nickname"));
                updateName.setString(1, name.searchText());
                updateName.setString(2, personId);
                updateName.setInt(3, names.getInt("position"));
                updateName.addBatch();
                // Sorted by position, so a person's first row is their primary name.
                if (!personId.equals(previousPerson)) {
                    updatePerson.setString(1, Person.sortName(PersonSort.GIVEN, name));
                    updatePerson.setString(2, Person.sortName(PersonSort.SURNAME, name));
                    updatePerson.setString(3, personId);
                    updatePerson.addBatch();
                    previousPerson = personId;
                }
            }
            updateName.executeBatch();
            updatePerson.executeBatch();
        }
    }
}
