package com.dulo.domain.event;

import com.dulo.domain.shared.Keys;
import com.dulo.domain.shared.ListSort;
import com.dulo.domain.shared.PagePosition;
import com.dulo.domain.shared.SortOrder;

/** What a list of events is sorted by. Events with the same value are sorted by id. */
public enum EventSort implements ListSort {
    /**
     * The date, the start of a range: {@link Event#sortKey()}. Undated events come last in both
     * orders, since having no date isn't earlier or later than any date.
     */
    DATE,
    /** When the event was added: the order of their ids, which are UUIDv7. */
    CREATED,
    ;

    /**
     * The sort key of undated events in descending order of {@link #DATE}: the empty text, which
     * sorts below every date, so they come last there too.
     */
    public static final String UNDATED_DESCENDING_SORT_KEY = "";

    /** Stable external name, e.g. {@code date}, used in the API. */
    @Override
    public String key() {
        return Keys.key(this);
    }

    /**
     * Where the event lies in the list, in the given order. Its sort key is the value the list
     * compares, as text: what a cursor holds.
     */
    public PagePosition position(final Event event, final SortOrder order) {
        final String sortKey =
                switch (this) {
                    case DATE ->
                            order == SortOrder.DESC
                                            && Event.UNDATED_SORT_KEY.equals(event.sortKey())
                                    ? UNDATED_DESCENDING_SORT_KEY
                                    : event.sortKey();
                    case CREATED -> event.id().toString();
                };
        return new PagePosition(sortKey, event.id().value());
    }
}
