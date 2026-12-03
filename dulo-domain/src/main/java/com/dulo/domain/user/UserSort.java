package com.dulo.domain.user;

import com.dulo.domain.shared.Keys;
import com.dulo.domain.shared.ListSort;

import java.util.Optional;

/** What a list of users is sorted by. Users with the same value are sorted by id. */
public enum UserSort implements ListSort {
    /** When the user first signed in: the order of their ids, which are UUIDv7. */
    FIRST_SIGN_IN,
    /** The {@link User#sortName() sort name}. */
    NAME,
    /** When the user last signed in. */
    LAST_SIGN_IN,
    ;

    /** The sort with the given {@link #key()}, ignoring case. */
    public static Optional<UserSort> fromKey(final String key) {
        return Keys.fromKey(UserSort.class, key);
    }

    /** Stable external name, e.g. {@code last-sign-in}, used in the API. */
    @Override
    public String key() {
        return Keys.key(this);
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
