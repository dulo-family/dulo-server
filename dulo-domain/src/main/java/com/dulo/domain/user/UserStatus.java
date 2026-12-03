package com.dulo.domain.user;

import java.util.Arrays;
import java.util.Locale;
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
        return Arrays.stream(values()).filter(s -> s.key().equalsIgnoreCase(key)).findFirst();
    }

    /** Stable external name, e.g. {@code pending}, used in the API and the database. */
    public String key() {
        return this.name().toLowerCase(Locale.ROOT);
    }
}
