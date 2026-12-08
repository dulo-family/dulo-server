package com.dulo.core.testing;

import com.dulo.domain.access.Role;
import com.dulo.domain.user.ExternalIdentity;
import com.dulo.domain.user.User;
import com.dulo.domain.user.UserId;
import com.dulo.domain.user.UserStatus;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Set;

/** Builds users for tests. */
public final class Users {

    private static final Instant NOW = Instant.parse("2026-11-13T10:00:00Z");

    private Users() {}

    /** A new user with the given status and manual roles, not stored yet. */
    public static User user(final UserStatus status, final Role... roles) {
        return named(null, status, roles);
    }

    /** A new user with the name the identity provider reports, not stored yet. */
    public static User named(
            final @Nullable String name, final UserStatus status, final Role... roles) {
        return User.register(
                        new ExternalIdentity("test", UserId.newId().toString()),
                        null,
                        name,
                        status,
                        Set.of(),
                        NOW)
                .withManualRoles(Set.of(roles));
    }
}
