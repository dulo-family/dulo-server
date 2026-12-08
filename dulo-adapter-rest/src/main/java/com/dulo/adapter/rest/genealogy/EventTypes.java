package com.dulo.adapter.rest.genealogy;

import com.dulo.domain.event.EventType;

/** Reads event types from requests. */
public final class EventTypes {

    private EventTypes() {}

    /**
     * @throws IllegalArgumentException for an unknown type
     */
    public static EventType parse(final String key) {
        return EventType.fromKey(key)
                .orElseThrow(() ->
                        new IllegalArgumentException("Unknown event type '%s'".formatted(key)));
    }
}
