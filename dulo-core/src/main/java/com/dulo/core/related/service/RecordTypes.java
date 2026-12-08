package com.dulo.core.related.service;

import com.dulo.core.audit.recording.RecordFields;
import com.dulo.core.audit.recording.RestorableFields;
import com.dulo.domain.audit.EntityType;
import com.dulo.domain.event.Event;
import com.dulo.domain.family.Family;
import com.dulo.domain.person.Person;
import com.dulo.domain.place.Place;

import java.util.Objects;
import java.util.Optional;

/**
 * How the records of the tree appear in the audit history. The wiring passes them in: the record
 * types' services use the readers here, so this package can't use theirs.
 */
public record RecordTypes(
        RestorableFields<Person> people,
        RestorableFields<Family> families,
        RestorableFields<Place> places,
        RestorableFields<Event> events) {

    public RecordTypes {
        Objects.requireNonNull(people, "people");
        Objects.requireNonNull(families, "families");
        Objects.requireNonNull(places, "places");
        Objects.requireNonNull(events, "events");
    }

    /** The fields of the type; empty for the administrative types. */
    public Optional<RecordFields<?>> of(final EntityType type) {
        return switch (type) {
            case PERSON -> Optional.of(this.people);
            case FAMILY -> Optional.of(this.families);
            case PLACE -> Optional.of(this.places);
            case EVENT -> Optional.of(this.events);
            case ROLE, TREE, USER -> Optional.empty();
        };
    }
}
