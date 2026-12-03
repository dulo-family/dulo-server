package com.dulo.domain.shared;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** Which way a list is sorted. */
public enum SortOrder {
    /** Smallest first: A to Z, oldest first. */
    ASC,
    /** Largest first: Z to A, newest first. */
    DESC,
    ;

    /** The order with the given {@link #key()}, ignoring case. */
    public static Optional<SortOrder> fromKey(final String key) {
        return Arrays.stream(values()).filter(o -> o.key().equalsIgnoreCase(key)).findFirst();
    }

    /** Stable external name, {@code asc} or {@code desc}, used in the API. */
    public String key() {
        return this.name().toLowerCase(Locale.ROOT);
    }
}
