package com.dulo.domain.access;

import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.Optional;

/** What a user may do, as one step: the highest of their roles, or none without roles. */
public enum AccessLevel {
    NONE(null),
    VIEWER(Role.VIEWER),
    CONTRIBUTOR(Role.CONTRIBUTOR),
    EDITOR(Role.EDITOR),
    ADMIN(Role.ADMIN),
    ;

    private final @Nullable Role role;

    AccessLevel(final @Nullable Role role) {
        this.role = role;
    }

    /** The level of a user with the roles. */
    public static AccessLevel of(final Collection<Role> roles) {
        final Optional<Role> highest = Role.highest(roles);
        return Arrays.stream(values())
                .filter(level -> level.role().equals(highest))
                .findFirst()
                .orElseThrow();
    }

    /** The level with the given {@link #key()}, ignoring case. */
    public static Optional<AccessLevel> fromKey(final String key) {
        return Arrays.stream(values()).filter(l -> l.key().equalsIgnoreCase(key)).findFirst();
    }

    /** The role that gives this level; empty for {@link #NONE}. */
    public Optional<Role> role() {
        return Optional.ofNullable(this.role);
    }

    /** Stable external name, e.g. {@code editor}; the roles' keys, and {@code none}. */
    public String key() {
        return this.name().toLowerCase(Locale.ROOT);
    }
}
