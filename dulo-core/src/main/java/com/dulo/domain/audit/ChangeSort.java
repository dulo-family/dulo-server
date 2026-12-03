package com.dulo.domain.audit;

import com.dulo.domain.shared.Keys;
import com.dulo.domain.shared.ListSort;
import com.dulo.domain.shared.PagePosition;

/** What a list of changes is sorted by. */
public enum ChangeSort implements ListSort {
    /** When the change was made: the order of the events' sequence numbers. */
    TIME,
    ;

    /** Where the event lies in the list: its sequence number, as text. */
    public static PagePosition position(final ChangeEvent event) {
        return new PagePosition(Long.toString(event.sequence()), event.id().value());
    }

    /** Stable external name: {@code time}. */
    @Override
    public String key() {
        return Keys.key(this);
    }
}
