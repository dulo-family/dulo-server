package com.dulo.domain.place;

import com.dulo.domain.shared.Keys;
import com.dulo.domain.shared.ListSort;

/** What a list of places is sorted by. */
public enum PlaceSort implements ListSort {
    /** The {@link Place#sortName() sort name}. */
    NAME,
    ;

    /** Stable external name: {@code name}. */
    @Override
    public String key() {
        return Keys.key(this);
    }
}
