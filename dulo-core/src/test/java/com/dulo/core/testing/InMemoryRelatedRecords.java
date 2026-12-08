package com.dulo.core.testing;

import com.dulo.core.related.port.in.EventSummary;
import com.dulo.core.related.port.in.FamilySummary;
import com.dulo.core.related.port.in.PersonSummary;
import com.dulo.core.related.port.in.PlaceSummary;
import com.dulo.core.related.port.in.RecordIds;
import com.dulo.core.related.port.in.RelatedRecords;
import com.dulo.core.related.port.out.RelatedRecordsRepository;
import com.dulo.domain.date.GenealogicalDate;
import com.dulo.domain.event.Event;
import com.dulo.domain.event.EventId;
import com.dulo.domain.event.EventType;
import com.dulo.domain.event.Participant;
import com.dulo.domain.event.ParticipantRole;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.person.Person;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.place.Place;
import com.dulo.domain.place.PlaceId;

import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Summarizes the records of the in-memory repositories the way the database query does. */
public final class InMemoryRelatedRecords implements RelatedRecordsRepository {

    private final InMemoryPeople people;
    private final InMemoryFamilies families;
    private final InMemoryPlaces places;
    private final InMemoryEvents events;

    public InMemoryRelatedRecords(
            final InMemoryPeople people,
            final InMemoryFamilies families,
            final InMemoryPlaces places,
            final InMemoryEvents events) {
        this.people = people;
        this.families = families;
        this.places = places;
        this.events = events;
    }

    @Override
    public RelatedRecords find(
            final RecordIds ids, final boolean withPeople, final boolean withLifeDates) {
        final Set<PersonId> personIds = new HashSet<>(ids.people());
        final Map<EventId, EventSummary> eventSummaries = new HashMap<>();
        for (final EventId id : ids.events()) {
            this.events
                    .find(id)
                    .ifPresent(event -> {
                        eventSummaries.put(id, EventSummary.of(event));
                        event.participants().forEach(p -> personIds.add(p.person()));
                    });
        }
        final Map<FamilyId, FamilySummary> familySummaries = new HashMap<>();
        for (final FamilyId id : ids.families()) {
            this.families
                    .find(id)
                    .ifPresent(family -> {
                        familySummaries.put(id, FamilySummary.of(family));
                        personIds.addAll(family.partners());
                    });
        }
        final Map<PersonId, PersonSummary> personSummaries = new HashMap<>();
        if (withPeople) {
            for (final PersonId id : personIds) {
                final Optional<Person> person = this.people.find(id);
                if (person.isPresent()) {
                    personSummaries.put(
                            id,
                            PersonSummary.of(
                                    person.get(),
                                    withLifeDates ? this.earliest(id, EventType.BIRTH) : null,
                                    withLifeDates ? this.earliest(id, EventType.DEATH) : null));
                }
            }
        }
        final Map<PlaceId, PlaceSummary> placeSummaries = new HashMap<>();
        for (final PlaceId start : ids.places()) {
            PlaceId next = start;
            while (next != null && !placeSummaries.containsKey(next)) {
                final Place place = this.places.find(next).orElse(null);
                if (place == null) {
                    break;
                }
                placeSummaries.put(next, PlaceSummary.of(place));
                next = place.enclosedBy();
            }
        }
        return new RelatedRecords(personSummaries, familySummaries, placeSummaries, eventSummaries);
    }

    /** The date of the earliest dated event of the type in which the person is a principal. */
    private @Nullable GenealogicalDate earliest(final PersonId person, final EventType type) {
        // Sorted by date, then by id.
        for (final Event event : this.events.findWithParticipant(person)) {
            if (event.type() == type
                    && event.date() != null
                    && event.participants()
                            .contains(new Participant(person, ParticipantRole.PRINCIPAL))) {
                return event.date();
            }
        }
        return null;
    }
}
