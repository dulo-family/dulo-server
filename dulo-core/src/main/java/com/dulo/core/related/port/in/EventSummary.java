package com.dulo.core.related.port.in;

import com.dulo.domain.date.GenealogicalDate;
import com.dulo.domain.event.Event;
import com.dulo.domain.event.EventId;
import com.dulo.domain.event.EventType;
import com.dulo.domain.event.Participant;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * An event, without its place, family and description.
 *
 * @param customType what happened, for custom events only
 * @param deleted whether the event is deleted: the summary then shows its last state
 */
public record EventSummary(
        EventId id,
        EventType type,
        @Nullable String customType,
        @Nullable GenealogicalDate date,
        List<Participant> participants,
        boolean deleted) {

    public EventSummary {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        participants = List.copyOf(participants);
    }

    public static EventSummary of(final Event event) {
        return summary(event, false);
    }

    /** A deleted event, in its last state. */
    public static EventSummary deleted(final Event event) {
        return summary(event, true);
    }

    private static EventSummary summary(final Event event, final boolean deleted) {
        return new EventSummary(
                event.id(),
                event.type(),
                event.customType(),
                event.date(),
                event.participants(),
                deleted);
    }
}
