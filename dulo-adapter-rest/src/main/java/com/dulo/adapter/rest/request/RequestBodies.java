package com.dulo.adapter.rest.request;

import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Objects;

/**
 * Checks on request bodies. Their records declare which members are required, for the OpenAPI
 * document, but Jackson leaves a member the JSON lacks null whatever the declaration says.
 */
public final class RequestBodies {

    private RequestBodies() {}

    /**
     * @throws IllegalArgumentException with the message if any of the values is null
     */
    public static void requirePresent(final String message, final @Nullable Object... values) {
        if (Arrays.stream(values).anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException(message);
        }
    }
}
