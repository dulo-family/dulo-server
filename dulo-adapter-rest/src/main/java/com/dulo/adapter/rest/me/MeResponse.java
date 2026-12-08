package com.dulo.adapter.rest.me;

import com.dulo.adapter.rest.access.FeatureAccess;
import com.dulo.adapter.rest.openapi.KeysOf;
import com.dulo.core.access.port.in.CurrentUserView;
import com.dulo.domain.access.Role;
import com.dulo.domain.user.User;
import com.dulo.domain.user.UserStatus;

import io.swagger.v3.oas.annotations.media.Schema;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.Set;

record MeResponse(
        String id,
        @Schema(description = "The identity provider the user signs in with.") String provider,
        @Nullable String email,
        @Nullable String displayName,
        @KeysOf(UserStatus.class) String status,
        @Schema(description = "True for the user who did the initial setup.") boolean root,
        @Schema(
                        description =
                                "Role keys (viewer, contributor, editor, admin), from the"
                                        + " identity provider's claims and assigned by hand. The"
                                        + " highest one counts.")
                List<String> roles,
        @Schema(description = "Roles mapped from the provider's claims at the last sign-in.")
                List<String> claimRoles,
        @Schema(description = "Roles an administrator assigned.") List<String> manualRoles,
        @Schema(
                        description =
                                "When the user first signed in, which is when they became a user."
                                        + " Null for users from before the change history.")
                @Nullable Instant firstSignIn,
        Instant lastSignIn,
        @Schema(
                        description =
                                "What the user may do right now, per enabled feature. Empty"
                                        + " while the account is not active.")
                List<FeatureAccess> permissions) {

    private static List<String> keys(final Set<Role> roles) {
        return roles.stream().map(Role::key).sorted().toList();
    }

    static MeResponse from(final CurrentUserView view) {
        final User user = view.user();
        return new MeResponse(
                user.id().toString(),
                user.externalIdentity().providerId(),
                user.email(),
                user.displayName(),
                user.status().key(),
                user.root(),
                keys(user.roles()),
                keys(user.claimRoles()),
                keys(user.manualRoles()),
                user.firstSignIn(),
                user.lastSignIn(),
                FeatureAccess.from(view.permissions()));
    }
}
