package com.dulo.adapter.persistence.jpa.shared;

import com.dulo.domain.shared.PagePosition;
import com.dulo.domain.shared.SortOrder;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Builds JPQL conditions for lists sorted by a column and then by id, read in pages. Ids are
 * compared as text, which is how the database sorts them.
 */
public final class Keyset {

    private static final char ESCAPE = '!';

    private final List<String> conditions = new ArrayList<>();
    private final Map<String, Object> parameters = new LinkedHashMap<>();

    /** A {@code like} pattern that finds the text anywhere, with its wildcards escaped. */
    public static String containing(final String text) {
        final StringBuilder pattern = new StringBuilder("%");
        for (final char c : text.toCharArray()) {
            if (c == ESCAPE || c == '%' || c == '_') {
                pattern.append(ESCAPE);
            }
            pattern.append(c);
        }
        return pattern.append('%').toString();
    }

    /** The escape clause that goes with {@link #containing}. */
    public static String escape() {
        return " escape '" + ESCAPE + "'";
    }

    /** The order by clause: the sort column, then the id, both in the given order. */
    public static String orderBy(
            final String sortColumn, final String idColumn, final SortOrder order) {
        final String direction = order == SortOrder.ASC ? "" : " desc";
        return " order by %s%s, %s%s".formatted(sortColumn, direction, idColumn, direction);
    }

    /** Adds a condition with its parameters. */
    public Keyset where(final String condition, final Map<String, Object> parameters) {
        this.conditions.add(condition);
        this.parameters.putAll(parameters);
        return this;
    }

    /**
     * Only rows after the position, in ascending order of a text column.
     *
     * @param sortColumn the JPQL path of the sort column, such as {@code p.sortName}
     * @param idColumn the JPQL path of the id, such as {@code p.id}
     */
    public Keyset after(
            final @Nullable PagePosition position, final String sortColumn, final String idColumn) {
        return this.after(position, sortColumn, key -> key, idColumn, SortOrder.ASC);
    }

    /**
     * Only rows after the position, in the given order.
     *
     * @param sortColumn the JPQL path of the sort column, such as {@code u.lastSignIn}
     * @param sortValue turns the position's sort key into a value of the sort column
     * @param idColumn the JPQL path of the id, such as {@code u.id}
     */
    public Keyset after(
            final @Nullable PagePosition position,
            final String sortColumn,
            final Function<String, Object> sortValue,
            final String idColumn,
            final SortOrder order) {
        if (position == null) {
            return this;
        }
        final String beyond = order == SortOrder.ASC ? ">" : "<";
        return this.where(
                "(%1$s %3$s :afterSort or (%1$s = :afterSort and %2$s %3$s :afterId))"
                        .formatted(sortColumn, idColumn, beyond),
                Map.of(
                        "afterSort",
                        sortValue.apply(position.sortKey()),
                        "afterId",
                        position.id().toString()));
    }

    /** The conditions, joined with {@code and}, as a where clause; empty for none. */
    public String whereClause() {
        return this.conditions.isEmpty() ? "" : " where " + String.join(" and ", this.conditions);
    }

    public Map<String, Object> parameters() {
        return Map.copyOf(this.parameters);
    }
}
