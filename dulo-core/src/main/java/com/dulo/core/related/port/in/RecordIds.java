package com.dulo.core.related.port.in;

import com.dulo.domain.audit.EntityType;
import com.dulo.domain.audit.Link;
import com.dulo.domain.event.Event;
import com.dulo.domain.event.EventId;
import com.dulo.domain.event.Participant;
import com.dulo.domain.family.Family;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.feature.Feature;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.place.Place;
import com.dulo.domain.place.PlaceId;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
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

    /** The people. */
    public static RecordIds people(final Collection<PersonId> people) {
        return new RecordIds(Set.copyOf(people), Set.of(), Set.of(), Set.of());
    }

    /** The family's partners and children. */
    public static RecordIds linkedFrom(final Family family) {
        return people(family.members());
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
     * The record of the type with the id. Anything but people, families, places and events is left
     * out.
     */
    public static RecordIds named(final EntityType type, final String id) {
        return switch (type) {
            case PERSON -> people(Set.of(PersonId.parse(id)));
            case FAMILY -> new RecordIds(Set.of(), Set.of(FamilyId.parse(id)), Set.of(), Set.of());
            case PLACE -> new RecordIds(Set.of(), Set.of(), Set.of(PlaceId.parse(id)), Set.of());
            case EVENT -> new RecordIds(Set.of(), Set.of(), Set.of(), Set.of(EventId.parse(id)));
            // Not records of the tree: nothing to summarize.
            case ROLE, TREE, USER -> none();
        };
    }

    /**
     * The records the links name. Links to anything but people, families, places and events are
     * left out.
     */
    public static RecordIds namedIn(final Collection<Link> links) {
        return union(
                links.stream().map(link -> named(link.entityType(), link.entityId())).toList());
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

    private static <T> Set<T> ifViewable(
            final Set<Feature> viewable, final Feature feature, final Set<T> ids) {
        return viewable.contains(feature) ? ids : Set.of();
    }

    private static <T> Set<T> without(final Set<T> ids, final Map<T, ?> summaries) {
        final Set<T> left = new HashSet<>(ids);
        left.removeAll(summaries.keySet());
        return left;
    }

    /** Whether there are no ids at all. */
    public boolean isEmpty() {
        return this.people.isEmpty()
                && this.families.isEmpty()
                && this.places.isEmpty()
                && this.events.isEmpty();
    }

    /** Only the ids of the types whose features are viewable. */
    public RecordIds viewableBy(final Set<Feature> viewable) {
        return new RecordIds(
                ifViewable(viewable, Feature.PEOPLE, this.people),
                ifViewable(viewable, Feature.FAMILIES, this.families),
                ifViewable(viewable, Feature.PLACES, this.places),
                ifViewable(viewable, Feature.EVENTS, this.events));
    }

    /** The ids that have no summary among the related records. */
    public RecordIds without(final RelatedRecords related) {
        return new RecordIds(
                without(this.people, related.people()),
                without(this.families, related.families()),
                without(this.places, related.places()),
                without(this.events, related.events()));
    }
}
