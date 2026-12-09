package com.dulo.core.testing;

import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.shared.PagePosition;
import com.dulo.domain.shared.SortOrder;

import java.util.Collection;
import java.util.Comparator;
import java.util.function.Function;

/** Keyset comparisons, as the database does them: ids are compared as text. */
final class Pages {

    private Pages() {}

    /**
     * The page of the items, as {@link com.dulo.adapter.persistence.jpa.shared.Keyset} reads it:
     * sorted by sort key, then by id as text, in the page's order; after its position; at most its
     * read limit.
     *
     * @param items every item that meets the filters, which is the total
     * @param sortKeys how the database compares the sort keys
     */
    static <T> PageRequest.Found<T> read(
            final Collection<T> items,
            final Function<T, PagePosition> position,
            final Comparator<String> sortKeys,
            final PageRequest<?> page) {
        final Comparator<PagePosition> ascending =
                Comparator.comparing(PagePosition::sortKey, sortKeys)
                        .thenComparing(p -> p.id().toString());
        final Comparator<PagePosition> order =
                page.order() == SortOrder.ASC ? ascending : ascending.reversed();
        final PagePosition after = page.after();
        return new PageRequest.Found<>(
                items.stream()
                        .filter(item ->
                                after == null || order.compare(position.apply(item), after) > 0)
                        .sorted(Comparator.comparing(position, order))
                        .limit(page.readLimit())
                        .toList(),
                items.size());
    }
}
