package com.dulo.domain.user;

import static org.assertj.core.api.Assertions.assertThat;

import com.dulo.domain.shared.SortOrder;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;

class UserSortTest {

    private static final Instant SIGNED_IN = Instant.parse("2026-11-13T10:00:00Z");

    private static User user(final String displayName, final String email) {
        return User.register(
                new ExternalIdentity("google", "subject"),
                email,
                displayName,
                UserStatus.ACTIVE,
                Set.of(),
                SIGNED_IN);
    }

    @Test
    void sortKeysAreTheSortedValuesAsText() {
        final User ivan = user("Иван Петров", "ivan@example.com");

        assertThat(UserSort.FIRST_SIGN_IN.sortKey(ivan)).isEqualTo(ivan.id().toString());
        assertThat(UserSort.NAME.sortKey(ivan)).isEqualTo("иван петров");
        assertThat(UserSort.LAST_SIGN_IN.sortKey(ivan)).isEqualTo("2026-11-13T10:00:00Z");
    }

    @Test
    void theSortNameFallsBackToTheEmail() {
        assertThat(User.sortName("Ána", "ana@example.com")).isEqualTo("ana");
        assertThat(User.sortName(null, "Ana@Example.com")).isEqualTo("ana@example.com");
        assertThat(User.sortName(null, null)).isEmpty();
    }

    @Test
    void sortsAndOrdersHaveKeys() {
        assertThat(UserSort.LAST_SIGN_IN.key()).isEqualTo("last-sign-in");
        assertThat(UserSort.fromKey("First-Sign-In")).contains(UserSort.FIRST_SIGN_IN);
        assertThat(UserSort.fromKey("email")).isEmpty();
        assertThat(SortOrder.fromKey("DESC")).contains(SortOrder.DESC);
        assertThat(SortOrder.ASC.key()).isEqualTo("asc");
        assertThat(SortOrder.fromKey("up")).isEmpty();
    }
}
