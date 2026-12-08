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
 */
public record EventSummary(
        EventId id,
        EventType type,
        @Nullable String customType,
        @Nullable GenealogicalDate date,
        List<Participant> participants) {

    public EventSummary {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        participants = List.copyOf(participants);
    }

    public static EventSummary of(final Event event) {
        return new EventSummary(
                event.id(), event.type(), event.customType(), event.date(), event.participants());
    }
}
