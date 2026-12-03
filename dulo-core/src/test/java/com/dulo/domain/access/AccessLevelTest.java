package com.dulo.domain.access;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import java.util.Set;

class AccessLevelTest {

    @Test
    void isTheHighestRole() {
        assertThat(AccessLevel.of(Set.of())).isEqualTo(AccessLevel.NONE);
        assertThat(AccessLevel.of(Set.of(Role.VIEWER))).isEqualTo(AccessLevel.VIEWER);
        assertThat(AccessLevel.of(Set.of(Role.EDITOR, Role.CONTRIBUTOR)))
                .isEqualTo(AccessLevel.EDITOR);
        assertThat(AccessLevel.of(Set.of(Role.ADMIN, Role.VIEWER))).isEqualTo(AccessLevel.ADMIN);
    }

    @Test
    void hasTheRolesKeysAndNone() {
        assertThat(AccessLevel.fromKey("None")).contains(AccessLevel.NONE);
        assertThat(AccessLevel.fromKey("contributor")).contains(AccessLevel.CONTRIBUTOR);
        assertThat(AccessLevel.fromKey("owner")).isEmpty();
        for (final Role role : Role.values()) {
            assertThat(AccessLevel.fromKey(role.key()).flatMap(AccessLevel::role)).contains(role);
        }
        assertThat(AccessLevel.NONE.role()).isEmpty();
    }
}
