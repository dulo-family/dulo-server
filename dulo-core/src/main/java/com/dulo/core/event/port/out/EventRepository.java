package com.dulo.core.event.port.out;

import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.event.Event;
import com.dulo.domain.event.EventId;
import com.dulo.domain.event.EventSort;
import com.dulo.domain.event.EventType;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.place.PlaceId;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Stores the events of the tree. */
public interface EventRepository {

    Optional<Event> find(EventId id);

    /**
     * A page of events, read as {@link PageRequest#readLimit()} items in the positions of {@link
     * EventSort#position}, and how many match on all pages. Null filters don't filter.
     *
     * @param person only the events the person takes part in, and with {@code families} those of
     *     the families the person is a partner in, such as their marriage
     * @param families the families the person is a partner in; ignored without a person
     * @param place only events at the place
     * @param family only events of the family
     * @param type only events of the type
     */
    PageRequest.Found<Event> find(
            @Nullable PersonId person,
            Set<FamilyId> families,
            @Nullable PlaceId place,
            @Nullable FamilyId family,
            @Nullable EventType type,
            PageRequest<EventSort> page);

    /** All events the person took part in, sorted by {@link Event#sortKey()}, then by id. */
    List<Event> findWithParticipant(PersonId participant);

    /** All events at the place, sorted like {@link #findWithParticipant}. */
    List<Event> findAtPlace(PlaceId place);

    /** All events of the family, sorted like {@link #findWithParticipant}. */
    List<Event> findOfFamily(FamilyId family);

    /**
     * Inserts a new event or updates an existing one.
     *
     * @return the stored event with its new version
     * @throws com.dulo.domain.shared.ConcurrentModificationException if {@code event.version()} is
     *     stale
     */
    Event save(Event event);

    /**
     * @throws com.dulo.domain.shared.ConcurrentModificationException if {@code event.version()} is
     *     stale
     */
    void delete(Event event);
}
