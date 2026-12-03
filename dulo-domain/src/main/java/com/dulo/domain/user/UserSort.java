package com.dulo.domain.user;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** What a list of users is sorted by. Users with the same value are sorted by id. */
public enum UserSort {
    /** When the user first signed in: the order of their ids, which are UUIDv7. */
    FIRST_SIGN_IN,
    /** The {@link User#sortName() sort name}. */
    NAME,
    /** When the user last signed in. */
    LAST_SIGN_IN,
    ;

    /** The sort with the given {@link #key()}, ignoring case. */
    public static Optional<UserSort> fromKey(final String key) {
        return Arrays.stream(values()).filter(s -> s.key().equalsIgnoreCase(key)).findFirst();
    }

    /** Stable external name, e.g. {@code last-sign-in}, used in the API. */
    public String key() {
        return this.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** The user's value this sort compares, as text: what a cursor holds. */
    public String sortKey(final User user) {
        return switch (this) {
            case FIRST_SIGN_IN -> user.id().toString();
            case NAME -> user.sortName();
            case LAST_SIGN_IN -> user.lastSignIn().toString();
        };
    }
}
