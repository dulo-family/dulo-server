package com.dulo.service.config;

import com.dulo.core.setup.port.out.SetupTokenPort;

import org.jspecify.annotations.Nullable;

import java.security.SecureRandom;

/** The setup token from {@code dulo.setup.token}, or a random one made on start. */
class SetupToken implements SetupTokenPort {

    /**
     * Letters and digits only, so a double-click selects the whole token in a terminal, a log
     * viewer or a browser.
     */
    private static final String ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    /** 43 characters of 62 kinds: 43 × log2(62) ≈ 256 bits. */
    private static final int LENGTH = 43;

    private final String token;
    private final boolean generated;

    SetupToken(final @Nullable String configured, final SecureRandom random) {
        if (configured == null || configured.isBlank()) {
            this.token = generate(random);
            this.generated = true;
        } else {
            this.token = configured;
            this.generated = false;
        }
    }

    private static String generate(final SecureRandom random) {
        final StringBuilder token = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            // nextInt(bound) is uniform, so every character is equally likely.
            token.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return token.toString();
    }

    @Override
    public String token() {
        return this.token;
    }

    /** True when the token was made on start, so the log is the only place to find it. */
    boolean generated() {
        return this.generated;
    }
}
