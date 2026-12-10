package com.dulo.core.testing;

import com.dulo.core.event.port.out.EventRepository;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.event.Event;
import com.dulo.domain.event.EventId;
import com.dulo.domain.event.EventSort;
import com.dulo.domain.event.EventType;
import com.dulo.domain.event.Participant;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.shared.ConcurrentModificationException;

import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/** Keeps events in a map, sorted, filtered and versioned like the real adapter. */
public final class InMemoryEvents implements EventRepository {

    private static final Comparator<Event> ORDER =
            Comparator.comparing(Event::sortKey).thenComparing(e -> e.id().toString());

    private final Map<EventId, Event> events = new LinkedHashMap<>();

    @Override
    public Optional<Event> find(final EventId id) {
        return Optional.ofNullable(this.events.get(id));
    }

    @Override
    public PageRequest.Found<Event> find(
            final @Nullable PersonId person,
            final Set<FamilyId> families,
            final @Nullable PlaceId place,
            final @Nullable FamilyId family,
            final @Nullable EventType type,
            final PageRequest<EventSort> page) {
        return Pages.read(
                this.events.values().stream()
                        .filter(e ->
                                person == null
                                        || e.participants().stream()
                                                .map(Participant::person)
                                                .anyMatch(person::equals)
                                        || e.family() != null && families.contains(e.family()))
                        .filter(e -> place == null || place.equals(e.place()))
                        .filter(e -> family == null || family.equals(e.family()))
                        .filter(e -> type == null || type == e.type())
                        .toList(),
                e -> page.sort().position(e, page.order()),
                Comparator.naturalOrder(),
                page);
    }

    @Override
    public List<Event> findWithParticipant(final PersonId participant) {
        return this.all(e ->
                e.participants().stream().map(Participant::person).anyMatch(participant::equals));
    }

    @Override
    public List<Event> findAtPlace(final PlaceId place) {
        return this.all(e -> place.equals(e.place()));
    }

    @Override
    public List<Event> findOfFamily(final FamilyId family) {
        return this.all(e -> family.equals(e.family()));
    }

    @Override
    public Event save(final Event event) {
        final long actual =
                Optional.ofNullable(this.events.get(event.id())).map(Event::version).orElse(0L);
        if (event.version() != actual) {
            throw new ConcurrentModificationException("Event", event.id(), event.version(), actual);
        }
        final boolean isNew = !this.events.containsKey(event.id());
        final Event stored =
                new Event(
                        event.id(),
                        event.type(),
                        event.customType(),
                        event.date(),
                        event.place(),
                        event.family(),
                        event.description(),
                        event.participants(),
                        isNew ? 0 : event.version() + 1);
        this.events.put(stored.id(), stored);
        return stored;
    }

    @Override
    public void delete(final Event event) {
        final Event stored = this.events.get(event.id());
        if (stored == null || stored.version() != event.version()) {
            throw new ConcurrentModificationException(
                    "Event", event.id(), event.version(), stored == null ? -1 : stored.version());
        }
        this.events.remove(event.id());
    }

    private List<Event> all(final Predicate<Event> filter) {
        return this.events.values().stream().filter(filter).sorted(ORDER).toList();
    }
}
