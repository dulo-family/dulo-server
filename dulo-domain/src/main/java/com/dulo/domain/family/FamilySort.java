package com.dulo.domain.family;

import com.dulo.domain.shared.Keys;
import com.dulo.domain.shared.ListSort;
import com.dulo.domain.shared.PagePosition;

/** What a list of families is sorted by. */
public enum FamilySort implements ListSort {
    /** When the family was added: the order of their ids, which are UUIDv7. */
    CREATED,
    ;

    /** Where the family lies in the list: its id is also its sort key. */
    public static PagePosition position(final Family family) {
        return new PagePosition(family.id().toString(), family.id().value());
    }

    /** Stable external name: {@code created}. */
    @Override
    public String key() {
        return Keys.key(this);
    }
}
