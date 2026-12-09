package com.dulo.adapter.persistence.jpa.shared;

import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.shared.PagePosition;
import com.dulo.domain.shared.SortOrder;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Builds JPQL conditions for lists sorted by a column and then by id, read in pages. Ids are
 * compared as text, which is how the database sorts them.
 */
public final class Keyset {

    private static final char ESCAPE = '!';

    private final List<String> conditions = new ArrayList<>();
    private final Map<String, Object> parameters = new LinkedHashMap<>();
    // The page's position, kept apart from the filters so that the count leaves it out.
    private final Map<String, Object> afterParameters = new LinkedHashMap<>();
    private @Nullable String after;
    private String orderBy = "";
    private int maxResults = Integer.MAX_VALUE;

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

    private static String whereClause(final List<String> conditions) {
        return conditions.isEmpty() ? "" : " where " + String.join(" and ", conditions);
    }

    /** The order by clause: the sort column, then the id, both in the given order. */
    private static String orderBy(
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
     * Only rows after the position, in the given order.
     *
     * @param sortColumn the JPQL path of the sort column, such as {@code u.lastSignIn}
     * @param sortValue turns the position's sort key into a value of the sort column
     * @param idColumn the JPQL path of the id, such as {@code u.id}
     */
    private Keyset after(
            final @Nullable PagePosition position,
            final String sortColumn,
            final Function<String, Object> sortValue,
            final String idColumn,
            final SortOrder order) {
        if (position == null) {
            return this;
        }
        final String beyond = order == SortOrder.ASC ? ">" : "<";
        this.after =
                "(%1$s %3$s :afterSort or (%1$s = :afterSort and %2$s %3$s :afterId))"
                        .formatted(sortColumn, idColumn, beyond);
        this.afterParameters.put("afterSort", sortValue.apply(position.sortKey()));
        this.afterParameters.put("afterId", position.id().toString());
        return this;
    }

    /**
     * Reads the page: only rows after its position, sorted by the column and then by id in its
     * order, at most its {@link PageRequest#readLimit()}.
     *
     * @param sortColumn the JPQL path of the sort column, such as {@code u.lastSignIn}, or an
     *     expression of the row
     * @param sortValue turns a sort key from a cursor into a value of the sort column
     * @param idColumn the JPQL path of the id, such as {@code u.id}
     * @throws IllegalArgumentException if the cursor's sort key isn't a value of the column
     */
    public Keyset page(
            final PageRequest<?> page,
            final String sortColumn,
            final Function<String, Object> sortValue,
            final String idColumn) {
        this.after(
                page.after(),
                sortColumn,
                key -> {
                    try {
                        return sortValue.apply(key);
                    } catch (final RuntimeException e) {
                        throw new IllegalArgumentException(
                                "Invalid cursor; start again from the first page", e);
                    }
                },
                idColumn,
                page.order());
        this.maxResults = page.readLimit();
        return this.sorted(sortColumn, idColumn, page.order());
    }

    /**
     * Sorts the rows by the column and then by id, in the order, without a page: to read all of
     * them.
     *
     * @param sortColumn the JPQL path or expression of the sort column, such as {@code e.sortKey}
     * @param idColumn the JPQL path of the id, such as {@code e.id}
     */
    public Keyset sorted(final String sortColumn, final String idColumn, final SortOrder order) {
        this.orderBy = orderBy(sortColumn, idColumn, order);
        return this;
    }

    /**
     * Runs the query with the conditions, and the order and size of the {@link #page}.
     *
     * @param select the query without conditions, such as {@code select u from UserJpaEntity u}
     */
    public <E> List<E> list(
            final EntityManager entityManager, final String select, final Class<E> type) {
        final List<String> all = new ArrayList<>(this.conditions);
        Optional.ofNullable(this.after).ifPresent(all::add);
        final TypedQuery<E> query =
                entityManager.createQuery(select + whereClause(all) + this.orderBy, type);
        this.parameters.forEach(query::setParameter);
        this.afterParameters.forEach(query::setParameter);
        return query.setMaxResults(this.maxResults).getResultList();
    }

    /**
     * Counts the rows that meet the conditions, on all pages: the page's position and size don't
     * count.
     *
     * @param select the count without conditions: {@code select count(u) from UserJpaEntity u}
     */
    public long count(final EntityManager entityManager, final String select) {
        final TypedQuery<Long> query =
                entityManager.createQuery(select + this.whereClause(), Long.class);
        this.parameters.forEach(query::setParameter);
        return query.getSingleResult();
    }

    /**
     * The conditions, joined with {@code and}, as a where clause; empty for none. The page's
     * position isn't part of it.
     */
    public String whereClause() {
        return whereClause(this.conditions);
    }

    public Map<String, Object> parameters() {
        return Map.copyOf(this.parameters);
    }
}
