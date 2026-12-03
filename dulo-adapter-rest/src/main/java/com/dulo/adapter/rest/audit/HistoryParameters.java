package com.dulo.adapter.rest.audit;

import com.dulo.core.audit.port.in.HistoryFilter;
import com.dulo.domain.user.UserId;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Optional;

/**
 * The query parameters of a record's history, which every record type's controller declares the
 * same way, with these descriptions.
 */
public final class HistoryParameters {

    public static final String ACTOR_DESCRIPTION = "Only changes by the user with this id.";
    public static final String FROM_DESCRIPTION = "Only changes at or after this time (ISO 8601).";
    public static final String TO_DESCRIPTION = "Only changes before this time (ISO 8601).";
    public static final String ORDER_DESCRIPTION =
            "`desc` (the default): newest first. `asc`: oldest first.";
    public static final String DEFAULT_ORDER = "desc";
    public static final String BAD_REQUEST_DESCRIPTION =
            "An invalid id or actor, an unknown order, an invalid limit or time range, or a cursor"
                    + " that is invalid or comes from another order. The problem type is"
                    + " `urn:dulo:problem:validation`.";

    private HistoryParameters() {}

    /**
     * The filter the parameters ask for.
     *
     * @throws IllegalArgumentException for an invalid actor id, or {@code from} not before {@code
     *     to}
     */
    public static HistoryFilter filter(
            final @Nullable String actor,
            final @Nullable Instant from,
            final @Nullable Instant to) {
        return new HistoryFilter(
                Optional.ofNullable(actor)
                        .filter(a -> !a.isEmpty())
                        .map(UserId::parse)
                        .orElse(null),
                from,
                to);
    }
}
