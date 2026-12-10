package com.dulo.core.event.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dulo.core.audit.port.in.HistoryFilter;
import com.dulo.core.event.port.in.ManageEventsUseCase.EventContent;
import com.dulo.core.event.port.in.ManageEventsUseCase.EventFilter;
import com.dulo.core.family.port.in.ManageFamiliesUseCase.FamilyContent;
import com.dulo.core.person.port.in.ManagePeopleUseCase.PersonContent;
import com.dulo.core.place.port.in.ManagePlacesUseCase.PlaceContent;
import com.dulo.core.related.port.in.Related;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.core.testing.Genealogy;
import com.dulo.core.testing.Requests;
import com.dulo.domain.access.AccessDeniedException;
import com.dulo.domain.access.Role;
import com.dulo.domain.audit.ChangeEvent;
import com.dulo.domain.audit.ChangeKind;
import com.dulo.domain.audit.FieldChange;
import com.dulo.domain.date.DateModifier;
import com.dulo.domain.date.GenealogicalDate;
import com.dulo.domain.date.PartialDate;
import com.dulo.domain.event.Event;
import com.dulo.domain.event.EventId;
import com.dulo.domain.event.EventSort;
import com.dulo.domain.event.EventType;
import com.dulo.domain.event.Participant;
import com.dulo.domain.event.ParticipantRole;
import com.dulo.domain.family.Child;
import com.dulo.domain.family.ChildRelation;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.family.RelationshipType;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.person.Sex;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.place.PlaceType;
import com.dulo.domain.shared.ConcurrentModificationException;
import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.shared.NotFoundException;
import com.dulo.domain.shared.SortOrder;
import com.dulo.domain.user.UserId;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

class EventServiceTest {

    private final Genealogy tree = new Genealogy();
    private final EventService service = this.tree.eventService();
    private final UserId editor = this.tree.user(Role.EDITOR);
    private final PersonId anna =
            this.tree
                    .personService()
                    .createPerson(this.editor, new PersonContent(List.of(), Sex.FEMALE, null))
                    .id();
    private final PlaceId church =
            this.tree
                    .placeService()
                    .createPlace(
                            this.editor,
                            new PlaceContent("St. Anna", PlaceType.BUILDING, null, null, null))
                    .value()
                    .id();

    private EventContent birth(final @Nullable GenealogicalDate date) {
        return new EventContent(
                EventType.BIRTH,
                null,
                date,
                this.church,
                null,
                null,
                List.of(new Participant(this.anna, ParticipantRole.PRINCIPAL)));
    }

    private List<Event> eventsOf(final PersonId person) {
        return this.service
                .events(
                        this.editor,
                        new EventFilter(person, null, null, null),
                        PageRequest.of(EventSort.DATE, SortOrder.ASC, null, 50))
                .value()
                .items();
    }

    @Test
    void createsReadsReplacesAndDeletesEvents() {
        final GenealogicalDate about1890 =
                new GenealogicalDate(
                        DateModifier.ABOUT, new PartialDate(1890, 5, null), null, "abt May 1890");
        final Event birth = this.service.createEvent(this.editor, this.birth(about1890)).value();

        final Related<Event> read = this.service.event(this.editor, birth.id());
        assertThat(read.value()).isEqualTo(birth);
        // Read with the event: its participant and its place.
        assertThat(read.related().people().keySet())
                .containsExactlyElementsOf(
                        birth.participants().stream().map(Participant::person).toList());
        assertThat(read.related().places()).containsOnlyKeys(birth.place());
        assertThat(
                        this.service
                                .eventHistory(
                                        this.editor,
                                        birth.id(),
                                        HistoryFilter.all(),
                                        Requests.WHOLE_HISTORY)
                                .changes()
                                .items()
                                .getFirst()
                                .changes())
                .contains(
                        new FieldChange(
                                "date",
                                null,
                                Map.of(
                                        "modifier", "about",
                                        "start", Map.of("year", 1890, "month", 5),
                                        "text", "abt May 1890")),
                        new FieldChange(
                                "participants",
                                null,
                                List.of(
                                        Map.of(
                                                "person",
                                                this.anna.toString(),
                                                "role",
                                                "principal"))));
        final Event changed =
                this.service
                        .replaceEvent(
                                this.editor,
                                birth.id(),
                                birth.version(),
                                this.birth(GenealogicalDate.exact(new PartialDate(1890, 5, 17))))
                        .value();
        this.service.deleteEvent(this.editor, birth.id(), changed.version());

        assertThat(
                        this.service
                                .eventHistory(
                                        this.editor,
                                        birth.id(),
                                        HistoryFilter.all(),
                                        Requests.WHOLE_HISTORY)
                                .changes()
                                .items())
                .extracting(ChangeEvent::kind)
                .containsExactly(ChangeKind.CREATED, ChangeKind.CHANGED, ChangeKind.DELETED);
        assertThatThrownBy(() -> this.service.event(this.editor, birth.id()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void listsByDateWithFilters() {
        final Event undated = this.service.createEvent(this.editor, this.birth(null)).value();
        final Event late =
                this.service
                        .createEvent(
                                this.editor,
                                this.birth(GenealogicalDate.exact(PartialDate.ofYear(1920))))
                        .value();
        final Event early =
                this.service
                        .createEvent(
                                this.editor,
                                new EventContent(
                                        EventType.CUSTOM,
                                        "Harvest",
                                        GenealogicalDate.exact(PartialDate.ofYear(1890)),
                                        null,
                                        null,
                                        null,
                                        List.of()))
                        .value();

        final CursorPage<Event> first =
                this.service
                        .events(
                                this.editor,
                                EventFilter.all(),
                                PageRequest.of(EventSort.DATE, SortOrder.ASC, null, 2))
                        .value();
        assertThat(first.items()).containsExactly(early, late);
        assertThat(
                        this.service
                                .events(
                                        this.editor,
                                        EventFilter.all(),
                                        PageRequest.of(
                                                EventSort.DATE, SortOrder.ASC, first.next(), 2))
                                .value()
                                .items())
                .containsExactly(undated);
        assertThat(
                        this.service
                                .events(
                                        this.editor,
                                        new EventFilter(
                                                this.anna, this.church, null, EventType.BIRTH),
                                        PageRequest.of(EventSort.DATE, SortOrder.ASC, null, 50))
                                .value()
                                .items())
                .containsExactly(late, undated);
        assertThat(
                        this.service
                                .events(
                                        this.editor,
                                        new EventFilter(null, null, null, EventType.DEATH),
                                        PageRequest.of(EventSort.DATE, SortOrder.ASC, null, 50))
                                .value()
                                .items())
                .isEmpty();
    }

    @Test
    void listsAPersonsEventsWithThoseOfTheirFamilies() {
        final PersonId husband =
                this.tree
                        .personService()
                        .createPerson(this.editor, new PersonContent(List.of(), Sex.MALE, null))
                        .id();
        final PersonId daughter =
                this.tree
                        .personService()
                        .createPerson(this.editor, new PersonContent(List.of(), Sex.FEMALE, null))
                        .id();
        final FamilyId family =
                this.tree
                        .familyService()
                        .createFamily(
                                this.editor,
                                new FamilyContent(
                                        List.of(this.anna, husband),
                                        RelationshipType.MARRIED,
                                        List.of(new Child(daughter, ChildRelation.BIRTH))))
                        .value()
                        .id();
        final Event birth = this.service.createEvent(this.editor, this.birth(null)).value();
        // The partners take part through the family; the witness is named.
        final Event marriage =
                this.service
                        .createEvent(
                                this.editor,
                                new EventContent(
                                        EventType.MARRIAGE,
                                        null,
                                        GenealogicalDate.exact(PartialDate.ofYear(1912)),
                                        null,
                                        family,
                                        null,
                                        List.of(
                                                new Participant(
                                                        daughter, ParticipantRole.WITNESS))))
                        .value();

        assertThat(this.eventsOf(this.anna)).containsExactly(marriage, birth);
        assertThat(this.eventsOf(husband)).containsExactly(marriage);
        // A child of the family takes no part in its events through it.
        assertThat(this.eventsOf(daughter)).containsExactly(marriage);
        this.service.replaceEvent(
                this.editor,
                marriage.id(),
                marriage.version(),
                new EventContent(EventType.MARRIAGE, null, null, null, family, null, List.of()));
        assertThat(this.eventsOf(daughter)).isEmpty();
    }

    @Test
    void listsUndatedEventsLastInBothOrders() {
        final Event undated = this.service.createEvent(this.editor, this.birth(null)).value();
        final Event late =
                this.service
                        .createEvent(
                                this.editor,
                                this.birth(GenealogicalDate.exact(PartialDate.ofYear(1920))))
                        .value();
        final Event early =
                this.service
                        .createEvent(
                                this.editor,
                                this.birth(GenealogicalDate.exact(PartialDate.ofYear(1890))))
                        .value();

        // One event per page, so that each cursor crosses from the dated events to the undated.
        final List<Event> descending = new ArrayList<>();
        String after = null;
        do {
            final CursorPage<Event> page =
                    this.service
                            .events(
                                    this.editor,
                                    EventFilter.all(),
                                    PageRequest.of(EventSort.DATE, SortOrder.DESC, after, 1))
                            .value();
            descending.addAll(page.items());
            after = page.next();
        } while (after != null);
        assertThat(descending).containsExactly(late, early, undated);
    }

    @Test
    void listsInTheOrderOfCreation() {
        final List<Event> created =
                List.of(
                                this.service.createEvent(
                                        this.editor,
                                        this.birth(
                                                GenealogicalDate.exact(PartialDate.ofYear(1920)))),
                                this.service.createEvent(this.editor, this.birth(null)),
                                this.service.createEvent(
                                        this.editor,
                                        this.birth(
                                                GenealogicalDate.exact(PartialDate.ofYear(1890)))))
                        .stream()
                        .map(Related::value)
                        .toList();
        // Ids order events only to the millisecond, so the ids decide.
        final List<Event> byId =
                created.stream().sorted(Comparator.comparing(e -> e.id().toString())).toList();

        assertThat(
                        this.service
                                .events(
                                        this.editor,
                                        EventFilter.all(),
                                        PageRequest.of(EventSort.CREATED, SortOrder.ASC, null, 50))
                                .value()
                                .items())
                .containsExactlyElementsOf(byId);
        final CursorPage<Event> first =
                this.service
                        .events(
                                this.editor,
                                EventFilter.all(),
                                PageRequest.of(EventSort.CREATED, SortOrder.DESC, null, 2))
                        .value();
        assertThat(first.items()).containsExactly(byId.get(2), byId.get(1));
        assertThat(
                        this.service
                                .events(
                                        this.editor,
                                        EventFilter.all(),
                                        PageRequest.of(
                                                EventSort.CREATED, SortOrder.DESC, first.next(), 2))
                                .value()
                                .items())
                .containsExactly(byId.get(0));
        // A cursor reads on only in its own sort and order.
        assertThatThrownBy(() -> PageRequest.of(EventSort.DATE, SortOrder.DESC, first.next(), 2))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PageRequest.of(EventSort.CREATED, SortOrder.ASC, first.next(), 2))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void referencesMustExist() {
        assertThatThrownBy(() ->
                        this.service.createEvent(
                                this.editor,
                                new EventContent(
                                        EventType.BIRTH,
                                        null,
                                        null,
                                        null,
                                        null,
                                        null,
                                        List.of(
                                                new Participant(
                                                        PersonId.newId(),
                                                        ParticipantRole.PRINCIPAL)))))
                .hasMessageContaining("person");
        assertThatThrownBy(() ->
                        this.service.createEvent(
                                this.editor,
                                new EventContent(
                                        EventType.BIRTH,
                                        null,
                                        null,
                                        PlaceId.newId(),
                                        null,
                                        null,
                                        List.of())))
                .hasMessageContaining("place");
        assertThatThrownBy(() ->
                        this.service.createEvent(
                                this.editor,
                                new EventContent(
                                        EventType.MARRIAGE,
                                        null,
                                        null,
                                        null,
                                        FamilyId.newId(),
                                        null,
                                        List.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("family");
    }

    @Test
    void checksVersionsAccessAndExistence() {
        final Event birth = this.service.createEvent(this.editor, this.birth(null)).value();
        final UserId contributor = this.tree.user(Role.CONTRIBUTOR);

        assertThatThrownBy(() -> this.service.deleteEvent(contributor, birth.id(), 0))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() ->
                        this.service.replaceEvent(this.editor, birth.id(), 3, this.birth(null)))
                .isInstanceOf(ConcurrentModificationException.class);
        assertThatThrownBy(() -> this.service.deleteEvent(this.editor, birth.id(), 3))
                .isInstanceOf(ConcurrentModificationException.class);
        assertThatThrownBy(() ->
                        this.service
                                .eventHistory(
                                        this.editor,
                                        EventId.newId(),
                                        HistoryFilter.all(),
                                        Requests.WHOLE_HISTORY)
                                .changes()
                                .items())
                .isInstanceOf(NotFoundException.class);
    }
}
