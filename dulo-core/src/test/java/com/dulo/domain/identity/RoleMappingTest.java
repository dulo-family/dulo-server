package com.dulo.domain.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.dulo.domain.access.Role;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

class RoleMappingTest {

    private static final RoleMapping MAPPING =
            new RoleMapping(
                    Map.of("family-admins", Role.ADMIN, "family", Role.EDITOR), Role.VIEWER);

    @Test
    void mapsEveryMatchingClaimValue() {
        assertThat(MAPPING.mappedRoles(Set.of("family-admins", "family", "other")))
                .containsExactlyInAnyOrder(Role.ADMIN, Role.EDITOR);
        assertThat(MAPPING.mappedRoles(Set.of("family"))).containsExactly(Role.EDITOR);
    }

    @Test
    void mapsNothingWithoutAMatch() {
        assertThat(MAPPING.mappedRoles(Set.of("other"))).isEmpty();
        assertThat(MAPPING.defaultRoleIfAny()).contains(Role.VIEWER);
    }

    @Test
    void noneMapsNothing() {
        assertThat(RoleMapping.none().mappedRoles(Set.of("family"))).isEmpty();
        assertThat(RoleMapping.none().defaultRoleIfAny()).isEmpty();
    }
}
