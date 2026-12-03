package com.dulo.core.audit.port.in;

import com.dulo.domain.user.UserId;

import org.jspecify.annotations.Nullable;

import java.time.Instant;

/**
 * Which changes of a record's history to read. Null values don't filter.
 *
 * @param actor only changes by this user
 * @param from only changes at or after this instant
 * @param to only changes before this instant
 */
public record HistoryFilter(@Nullable UserId actor, @Nullable Instant from, @Nullable Instant to) {

    public HistoryFilter {
        if (from != null && to != null && !from.isBefore(to)) {
            throw new IllegalArgumentException("'from' must be before 'to'");
        }
    }

    /** No filter: the whole history. */
    public static HistoryFilter all() {
        return new HistoryFilter(null, null, null);
    }
}
