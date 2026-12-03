package com.dulo.domain.user;

import com.dulo.domain.shared.Keys;

import java.util.Optional;

public enum UserStatus {
    /** May use Dulo within the permissions of their roles. */
    ACTIVE,
    /** Signed in, waiting for an administrator's approval. */
    PENDING,
    /** Blocked by an administrator. */
    DISABLED,
    ;

    /** The status with the given {@link #key()}, ignoring case. */
    public static Optional<UserStatus> fromKey(final String key) {
        return Keys.fromKey(UserStatus.class, key);
    }

    /** Stable external name, e.g. {@code pending}, used in the API and the database. */
    public String key() {
        return Keys.key(this);
    }
}
