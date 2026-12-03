package com.dulo.service.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;

class SetupTokenTest {

    @Test
    void usesTheConfiguredToken() {
        final SetupToken token = new SetupToken("from-config", new SecureRandom());

        assertThat(token.token()).isEqualTo("from-config");
        assertThat(token.generated()).isFalse();
    }

    @Test
    void generatesARandomTokenOtherwise() {
        final SetupToken first = new SetupToken(null, new SecureRandom());
        final SetupToken second = new SetupToken("  ", new SecureRandom());

        assertThat(first.generated()).isTrue();
        assertThat(second.generated()).isTrue();
        assertThat(first.token()).isNotEqualTo(second.token());
    }

    @Test
    void generatesOnlyLettersAndDigits() {
        // Many tokens, so each of the 62 characters shows up and no other one slips through.
        final SecureRandom random = new SecureRandom();
        final StringBuilder all = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            final String token = new SetupToken(null, random).token();
            assertThat(token).hasSize(43).matches("[A-Za-z0-9]+");
            all.append(token);
        }

        assertThat(all.chars().distinct().count()).isEqualTo(62);
    }
}
