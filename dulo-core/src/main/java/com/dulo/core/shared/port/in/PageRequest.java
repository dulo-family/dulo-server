package com.dulo.core.shared.port.in;

import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.shared.Cursors;
import com.dulo.domain.shared.ListSort;
import com.dulo.domain.shared.PagePosition;
import com.dulo.domain.shared.SortOrder;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Function;

/**
 * Which page of a sorted list to read. Every list reads its pages this way: services pass it to
 * their repository and turn what it found into a {@link CursorPage} with {@link #page}.
 *
 * @param sort what the list is sorted by; items with the same value are sorted by id, in the same
 *     order
 * @param after where the previous page ended, or null for the first page
 * @param limit the page size, see {@link CursorPage#checkLimit(int)}
 */
public record PageRequest<S extends ListSort>(
        S sort, SortOrder order, @Nullable PagePosition after, int limit) {

    public PageRequest {
        CursorPage.checkLimit(limit);
    }

    /**
     * The page after the cursor.
     *
     * @param cursor the {@code next} cursor of the previous page, or null for the first page
     * @throws IllegalArgumentException if the limit is out of range, or the cursor is invalid or
     *     comes from a list with another sort or order
     */
    public static <S extends ListSort> PageRequest<S> of(
            final S sort, final SortOrder order, final @Nullable String cursor, final int limit) {
        return new PageRequest<>(
                sort, order, Cursors.decodePosition(cursor, sort.key(), order.key()), limit);
    }

    /**
     * How many items to read: one more than the limit, which tells whether there is a next page.
     */
    public int readLimit() {
        return limit + 1;
    }

    /**
     * The page of the items read with {@link #readLimit()}, with the cursor of the next page.
     *
     * @param position where an item lies in the sort order
     */
    public <T> CursorPage<T> page(final List<T> found, final Function<T, PagePosition> position) {
        return Cursors.page(found, limit, position, sort.key(), order.key());
    }
}
