package com.dulo.adapter.rest.access;

import com.dulo.domain.access.Access;
import com.dulo.domain.access.Permissions;
import com.dulo.domain.feature.Feature;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Arrays;
import java.util.List;

/** The access granted on one feature. */
public record FeatureAccess(
        @Schema(description = "Feature key, e.g. `people`.", example = "people") String feature,
        @Schema(description = "Allowed access: view, create, edit, delete.") List<String> access) {

    /** One entry per feature with any access, in feature order. */
    public static List<FeatureAccess> from(final Permissions permissions) {
        return Arrays.stream(Feature.values())
                .filter(f -> !permissions.accessTo(f).isEmpty())
                .map(f ->
                        new FeatureAccess(
                                f.key(),
                                permissions.accessTo(f).stream()
                                        .sorted()
                                        .map(Access::key)
                                        .toList()))
                .toList();
    }
}
