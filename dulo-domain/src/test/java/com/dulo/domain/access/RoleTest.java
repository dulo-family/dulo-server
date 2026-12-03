package com.dulo.domain.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.dulo.domain.feature.Feature;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

class RoleTest {

    @Test
    void eachLevelAllowsEverythingTheOneBeforeItDoes() {
        final Role[] roles = Role.values();
        for (int i = 1; i < roles.length; i++) {
            assertThat(roles[i].permissions().covers(roles[i - 1].permissions()))
                    .as("%s covers %s", roles[i], roles[i - 1])
                    .isTrue();
            assertThat(roles[i - 1].permissions().covers(roles[i].permissions()))
                    .as("%s allows more than %s", roles[i], roles[i - 1])
                    .isFalse();
        }
    }

    @Test
    void onlyAdminAdministers() {
        assertThat(Role.ADMIN.permissions()).isEqualTo(Permissions.all());
        assertThat(List.of(Role.VIEWER, Role.CONTRIBUTOR, Role.EDITOR))
                .noneMatch(r -> r.permissions().allows(Feature.ADMINISTRATION, Access.VIEW));
    }

    @Test
    void editorDeletesButContributorDoesNot() {
        assertThat(Role.EDITOR.permissions().allows(Feature.PEOPLE, Access.DELETE)).isTrue();
        assertThat(Role.CONTRIBUTOR.permissions().allows(Feature.PEOPLE, Access.EDIT)).isTrue();
        assertThat(Role.CONTRIBUTOR.permissions().allows(Feature.PEOPLE, Access.DELETE)).isFalse();
    }

    @Test
    void viewerOnlyViews() {
        final Permissions viewer = Role.VIEWER.permissions();

        assertThat(viewer.allows(Feature.PLACES, Access.VIEW)).isTrue();
        assertThat(viewer.allows(Feature.MAP_VIEW, Access.VIEW)).isTrue();
        assertThat(viewer.allows(Feature.PLACES, Access.CREATE)).isFalse();
        assertThat(viewer.allows(Feature.AUDIT_LOG, Access.VIEW)).isFalse();
    }

    @Test
    void viewsAreReadOnly() {
        assertThat(Role.EDITOR.permissions().accessTo(Feature.TIMELINE))
                .containsExactly(Access.VIEW);
        assertThat(Role.EDITOR.permissions().accessTo(Feature.AUDIT_LOG))
                .containsExactly(Access.VIEW);
    }

    @Test
    void permissionsAreTheHighestRoles() {
        assertThat(Role.permissionsOf(Set.of(Role.VIEWER, Role.EDITOR)))
                .isEqualTo(Role.EDITOR.permissions());
        assertThat(Role.permissionsOf(Set.of())).isEqualTo(Permissions.none());
    }

    @Test
    void keysAreLowercase() {
        assertThat(Role.ADMIN.key()).isEqualTo("admin");
        assertThat(Role.ADMIN).hasToString("admin");
        assertThat(Role.fromKey("Editor")).contains(Role.EDITOR);
        assertThat(Role.fromKey("moderator")).isEmpty();
    }
}
