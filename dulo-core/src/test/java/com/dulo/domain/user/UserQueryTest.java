package com.dulo.domain.user;

import static org.assertj.core.api.Assertions.assertThat;

import com.dulo.domain.access.AccessLevel;
import com.dulo.domain.access.Role;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

class UserQueryTest {

    private static final User IVAN =
            User.register(
                            new ExternalIdentity("google", "ivan"),
                            "ivan@example.com",
                            "Иван Петров",
                            UserStatus.ACTIVE,
                            Set.of(Role.VIEWER),
                            Instant.parse("2026-11-13T10:00:00Z"))
                    .withManualRoles(Set.of(Role.EDITOR));

    @Test
    void usersHaveALevelAndASearchKey() {
        assertThat(IVAN.level()).isEqualTo(AccessLevel.EDITOR);
        assertThat(IVAN.searchKey()).isEqualTo("ivan petrov ivan@example.com");
    }

    @Test
    void matchesEveryFilterThatIsSet() {
        assertThat(UserQuery.all().matches(IVAN)).isTrue();
        assertThat(
                        new UserQuery(
                                        List.of("petrov", "example"),
                                        AccessLevel.EDITOR,
                                        "google",
                                        UserStatus.ACTIVE)
                                .matches(IVAN))
                .isTrue();
        assertThat(new UserQuery(List.of("petrova"), null, null, null).matches(IVAN)).isFalse();
        assertThat(new UserQuery(List.of(), AccessLevel.VIEWER, null, null).matches(IVAN))
                .isFalse();
        assertThat(new UserQuery(List.of(), null, "keycloak", null).matches(IVAN)).isFalse();
        assertThat(new UserQuery(List.of(), null, null, UserStatus.PENDING).matches(IVAN))
                .isFalse();
        assertThat(
                        new UserQuery(List.of(), null, null, UserStatus.PENDING)
                                .withAnyStatus()
                                .matches(IVAN))
                .isTrue();
    }
}
