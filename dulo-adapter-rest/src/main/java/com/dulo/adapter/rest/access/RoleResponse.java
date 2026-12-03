package com.dulo.adapter.rest.access;

import com.dulo.domain.access.Role;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** A built-in role and what it may do. */
public record RoleResponse(
        @Schema(allowableValues = {"viewer", "contributor", "editor", "admin"}) String key,
        @Schema(description = "English name. Clients show a translation of the key instead.")
                String name,
        List<FeatureAccess> permissions) {

    public static RoleResponse from(final Role role) {
        return new RoleResponse(
                role.key(), role.displayName(), FeatureAccess.from(role.permissions()));
    }
}
