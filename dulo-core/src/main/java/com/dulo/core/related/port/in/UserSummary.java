package com.dulo.core.related.port.in;

import com.dulo.domain.user.UserId;

import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * A user, by name only.
 *
 * @param name the name the identity provider reported at the user's last sign-in; null without one
 * @param deleted whether the user is deleted: the name is then the one they had last
 */
public record UserSummary(UserId id, @Nullable String name, boolean deleted) {

    public UserSummary {
        Objects.requireNonNull(id, "id");
    }
}
