package com.dulo.core.event.port.in;

import com.dulo.core.audit.port.in.HistoryFilter;
import com.dulo.core.audit.port.in.HistoryPage;
import com.dulo.core.related.port.in.Related;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.audit.ChangeEventId;
import com.dulo.domain.audit.ChangeSort;
import com.dulo.domain.date.GenealogicalDate;
import com.dulo.domain.event.Event;
import com.dulo.domain.event.EventId;
import com.dulo.domain.event.EventSort;
import com.dulo.domain.event.EventType;
import com.dulo.domain.event.Participant;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.user.UserId;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Lists, reads and changes events. Needs the {@code events} feature, with the access each method
 * names. Records and pages come with summaries of the records they link to, of the types the caller
 * may view, read in the same unit of work.
 */
public interface ManageEventsUseCase {

    /**
     * One page of events. Sorted by date, undated events are last in both orders. Needs view
     * access.
     *
     * @throws com.dulo.domain.access.AccessDeniedException if the caller may not view events
     */
    Related<CursorPage<Event>> events(
            UserId caller, EventFilter filter, PageRequest<EventSort> page);

    /**
     * Needs view access.
     *
     * @throws com.dulo.domain.shared.NotFoundException if the event doesn't exist
     */
    Related<Event> event(UserId caller, EventId id);

    /**
     * Needs create access.
     *
     * @throws IllegalArgumentException if a participant, the place or the family doesn't exist
     */
    Related<Event> createEvent(UserId caller, EventContent content);

    /**
     * Replaces everything about the event. Needs edit access.
     *
     * @param expectedVersion the version the caller saw
     * @throws com.dulo.domain.shared.NotFoundException if the event doesn't exist
     * @throws com.dulo.domain.shared.ConcurrentModificationException if the version is stale
     * @throws IllegalArgumentException if a participant, the place or the family doesn't exist
     */
    Related<Event> replaceEvent(
            UserId caller, EventId id, long expectedVersion, EventContent content);

    /**
     * Deletes the event. Nothing refers to events, so it needs no confirmation. Needs delete
     * access.
     *
     * @throws com.dulo.domain.shared.NotFoundException if the event doesn't exist
     * @throws com.dulo.domain.shared.ConcurrentModificationException if the version is stale
     */
    void deleteEvent(UserId caller, EventId id, long expectedVersion);

    /**
     * Brings the event back to its state right after one of its changes, as a new change. Needs
     * edit access, or create access for a deleted event.
     *
     * @param eventId the change whose result to restore
     * @param expectedVersion the version the caller saw; required while the event exists
     * @param confirmed whether to restore even if some links can't come back, leaving them out
     * @throws com.dulo.domain.shared.NotFoundException if the event never existed, or the change
     *     isn't one of its
     * @throws IllegalArgumentException if the change is a deletion
     * @throws com.dulo.core.shared.port.in.VersionRequiredException if the event exists and no
     *     version is given
     * @throws com.dulo.domain.shared.ConcurrentModificationException if the version is stale
     * @throws com.dulo.core.shared.port.in.RestoreConflictException if some links can't come back
     *     and the restore is not confirmed
     */
    Related<Event> restoreEvent(
            UserId caller,
            EventId id,
            ChangeEventId eventId,
            @Nullable Long expectedVersion,
            boolean confirmed);

    /**
     * One page of the changes to the event, also after it was deleted. Needs view access. With the
     * names of the users who made them and of the records they name.
     *
     * @throws com.dulo.domain.shared.NotFoundException if the event never existed
     */
    HistoryPage eventHistory(
            UserId caller, EventId id, HistoryFilter filter, PageRequest<ChangeSort> page);

    /**
     * Which events to list. Null values don't filter.
     *
     * @param person only the person's events: those they took part in, and those of the families
     *     they are a partner in
     * @param place only events at the place
     * @param family only events of the family
     * @param type only events of the type
     */
    record EventFilter(
            @Nullable PersonId person,
            @Nullable PlaceId place,
            @Nullable FamilyId family,
            @Nullable EventType type) {

        /** No filter: all events. */
        public static EventFilter all() {
            return new EventFilter(null, null, null, null);
        }
    }

    /**
     * Everything about an event that users set.
     *
     * @param customType what happened, for custom events only
     */
    record EventContent(
            EventType type,
            @Nullable String customType,
            @Nullable GenealogicalDate date,
            @Nullable PlaceId place,
            @Nullable FamilyId family,
            @Nullable String description,
            List<Participant> participants) {

        public EventContent {
            participants = List.copyOf(participants);
        }
    }
}
