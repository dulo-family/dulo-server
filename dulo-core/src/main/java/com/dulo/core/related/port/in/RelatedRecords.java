package com.dulo.core.related.port.in;

import com.dulo.domain.event.EventId;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.place.PlaceId;

import java.util.HashMap;
import java.util.Map;

/** Summaries of related records, by type and id. */
public record RelatedRecords(
        Map<PersonId, PersonSummary> people,
        Map<FamilyId, FamilySummary> families,
        Map<PlaceId, PlaceSummary> places,
        Map<EventId, EventSummary> events) {

    public RelatedRecords {
        people = Map.copyOf(people);
        families = Map.copyOf(families);
        places = Map.copyOf(places);
        events = Map.copyOf(events);
    }

    /** No related records. */
    public static RelatedRecords none() {
        return new RelatedRecords(Map.of(), Map.of(), Map.of(), Map.of());
    }

    private static <K, V> Map<K, V> both(final Map<K, V> first, final Map<K, V> second) {
        final Map<K, V> both = new HashMap<>(first);
        both.putAll(second);
        return both;
    }

    /** The summaries of both; for a record in both, the other's. */
    public RelatedRecords with(final RelatedRecords other) {
        return new RelatedRecords(
                both(this.people, other.people()),
                both(this.families, other.families()),
                both(this.places, other.places()),
                both(this.events, other.events()));
    }
}
