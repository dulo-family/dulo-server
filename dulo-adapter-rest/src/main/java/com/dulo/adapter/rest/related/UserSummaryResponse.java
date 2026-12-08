package com.dulo.adapter.rest.related;

import com.dulo.core.related.port.in.UserSummary;

import io.swagger.v3.oas.annotations.media.Schema;

import org.jspecify.annotations.Nullable;

@Schema(name = "UserSummary", description = "A user, by name only.")
public record UserSummaryResponse(
        String id,
        @Schema(
                        description =
                                "The name the identity provider reported at the user's last"
                                        + " sign-in. Null without one.")
                @Nullable String name,
        @Schema(
                        description =
                                "Whether the user is deleted; the name is then the one they had last.")
                boolean deleted) {

    static UserSummaryResponse from(final UserSummary user) {
        return new UserSummaryResponse(user.id().toString(), user.name(), user.deleted());
    }
}
