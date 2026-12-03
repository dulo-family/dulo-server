package com.dulo.adapter.rest.me;

import com.dulo.adapter.rest.access.FeatureAccess;
import com.dulo.core.access.port.in.CurrentUserView;
import com.dulo.domain.access.Role;
import com.dulo.domain.user.User;

import io.swagger.v3.oas.annotations.media.Schema;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

record MeResponse(
        String id,
        @Nullable String email,
        @Nullable String displayName,
        @Schema(allowableValues = {"active", "pending", "disabled"}) String status,
        @Schema(description = "True for the user who did the initial setup.") boolean root,
        @Schema(
                        description =
                                "Role keys (viewer, contributor, editor, admin), from the"
                                        + " identity provider's claims and assigned by hand. The"
                                        + " highest one counts.")
                List<String> roles,
        @Schema(
                        description =
                                "What the user may do right now, per enabled feature. Empty"
                                        + " while the account is not active.")
                List<FeatureAccess> permissions) {

    static MeResponse from(final CurrentUserView view) {
        final User user = view.user();
        return new MeResponse(
                user.id().toString(),
                user.email(),
                user.displayName(),
                user.status().name().toLowerCase(Locale.ROOT),
                user.root(),
                user.roles().stream().map(Role::key).sorted().toList(),
                FeatureAccess.from(view.permissions()));
    }
}
