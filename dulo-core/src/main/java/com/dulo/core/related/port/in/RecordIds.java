package com.dulo.core.related.port.in;

import com.dulo.domain.audit.Link;
import com.dulo.domain.event.Event;
import com.dulo.domain.event.EventId;
import com.dulo.domain.event.Participant;
import com.dulo.domain.family.Family;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.place.Place;
import com.dulo.domain.place.PlaceId;

import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/** The ids of records to summarize, by type. */
public record RecordIds(
        Set<PersonId> people, Set<FamilyId> families, Set<PlaceId> places, Set<EventId> events) {

    public RecordIds {
        people = Set.copyOf(people);
        families = Set.copyOf(families);
        places = Set.copyOf(places);
        events = Set.copyOf(events);
    }

    /** No records. */
    public static RecordIds none() {
        return new RecordIds(Set.of(), Set.of(), Set.of(), Set.of());
    }

    /** The family's partners and children. */
    public static RecordIds linkedFrom(final Family family) {
        return new RecordIds(Set.copyOf(family.members()), Set.of(), Set.of(), Set.of());
    }

    /** The larger place the place lies in, if any. */
    public static RecordIds linkedFrom(final Place place) {
        return new RecordIds(
                Set.of(),
                Set.of(),
                Optional.ofNullable(place.enclosedBy()).map(Set::of).orElse(Set.of()),
                Set.of());
    }

    /** The event's participants, its place and its family. */
    public static RecordIds linkedFrom(final Event event) {
        return new RecordIds(
                Set.copyOf(event.participants().stream().map(Participant::person).toList()),
                Optional.ofNullable(event.family()).map(Set::of).orElse(Set.of()),
                Optional.ofNullable(event.place()).map(Set::of).orElse(Set.of()),
                Set.of());
    }

    /**
     * The records the links name. Links to anything but people, families, places and events are
     * left out.
     */
    public static RecordIds namedIn(final Collection<Link> links) {
        final Set<PersonId> people = new HashSet<>();
        final Set<FamilyId> families = new HashSet<>();
        final Set<PlaceId> places = new HashSet<>();
        final Set<EventId> events = new HashSet<>();
        for (final Link link : links) {
            switch (link.entityType()) {
                case PERSON -> people.add(PersonId.parse(link.entityId()));
                case FAMILY -> families.add(FamilyId.parse(link.entityId()));
                case PLACE -> places.add(PlaceId.parse(link.entityId()));
                case EVENT -> events.add(EventId.parse(link.entityId()));
                case ROLE, TREE, USER -> {
                    // Not records of the tree: nothing to summarize.
                }
            }
        }
        return new RecordIds(people, families, places, events);
    }

    /** All the ids of all the sets. */
    public static RecordIds union(final Collection<RecordIds> all) {
        final Set<PersonId> people = new HashSet<>();
        final Set<FamilyId> families = new HashSet<>();
        final Set<PlaceId> places = new HashSet<>();
        final Set<EventId> events = new HashSet<>();
        for (final RecordIds ids : all) {
            people.addAll(ids.people());
            families.addAll(ids.families());
            places.addAll(ids.places());
            events.addAll(ids.events());
        }
        return new RecordIds(people, families, places, events);
    }

    /** Whether there are no ids at all. */
    public boolean isEmpty() {
        return this.people.isEmpty()
                && this.families.isEmpty()
                && this.places.isEmpty()
                && this.events.isEmpty();
    }
}
