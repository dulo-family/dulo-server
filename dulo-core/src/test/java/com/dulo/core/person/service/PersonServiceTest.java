package com.dulo.core.person.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dulo.core.audit.port.in.HistoryFilter;
import com.dulo.core.event.port.in.ManageEventsUseCase.EventContent;
import com.dulo.core.family.port.in.ManageFamiliesUseCase.FamilyContent;
import com.dulo.core.person.port.in.ManagePeopleUseCase.PersonContent;
import com.dulo.core.shared.port.in.HasLinksException;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.core.testing.Genealogy;
import com.dulo.core.testing.Requests;
import com.dulo.domain.access.AccessDeniedException;
import com.dulo.domain.access.Role;
import com.dulo.domain.audit.ChangeEvent;
import com.dulo.domain.audit.ChangeKind;
import com.dulo.domain.audit.ChangeSort;
import com.dulo.domain.audit.EntityType;
import com.dulo.domain.audit.FieldChange;
import com.dulo.domain.audit.Link;
import com.dulo.domain.event.Event;
import com.dulo.domain.event.EventType;
import com.dulo.domain.event.Participant;
import com.dulo.domain.event.ParticipantRole;
import com.dulo.domain.family.Child;
import com.dulo.domain.family.ChildRelation;
import com.dulo.domain.family.Family;
import com.dulo.domain.family.RelationshipType;
import com.dulo.domain.person.NameType;
import com.dulo.domain.person.Person;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.person.PersonName;
import com.dulo.domain.person.PersonSort;
import com.dulo.domain.person.Sex;
import com.dulo.domain.shared.ConcurrentModificationException;
import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.shared.NotFoundException;
import com.dulo.domain.shared.SortOrder;
import com.dulo.domain.tree.TreeSettings;
import com.dulo.domain.user.UserId;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

class PersonServiceTest {

    private final Genealogy tree = new Genealogy();
    private final PersonService service = this.tree.personService();
    private final UserId editor = this.tree.user(Role.EDITOR);

    private static PersonContent named(final String given, final String surname) {
        return new PersonContent(
                List.of(PersonName.of(NameType.BIRTH, given, surname)), Sex.UNKNOWN, null);
    }

    @Test
    void createsReadsReplacesAndDeletesPeople() {
        final Person anna =
                this.service.createPerson(
                        this.editor,
                        new PersonContent(
                                List.of(
                                        new PersonName(
                                                NameType.BIRTH,
                                                "Anna",
                                                "Müller",
                                                null,
                                                null,
                                                "Annie")),
                                Sex.FEMALE,
                                "Born on a farm"));
        assertThat(this.service.person(this.editor, anna.id())).isEqualTo(anna);

        final Person married =
                this.service.replacePerson(
                        this.editor,
                        anna.id(),
                        anna.version(),
                        new PersonContent(
                                List.of(
                                        PersonName.of(NameType.MARRIED, "Anna", "Schmidt"),
                                        anna.names().getFirst()),
                                Sex.FEMALE,
                                null));
        this.service.deletePerson(this.editor, anna.id(), married.version(), false);

        assertThat(this.tree.people().find(anna.id())).isEmpty();
        final List<ChangeEvent> history =
                this.service
                        .personHistory(
                                this.editor, anna.id(), HistoryFilter.all(), Requests.WHOLE_HISTORY)
                        .changes()
                        .items();
        assertThat(history)
                .extracting(ChangeEvent::kind)
                .containsExactly(ChangeKind.CREATED, ChangeKind.CHANGED, ChangeKind.DELETED);
        assertThat(history.getFirst().changes())
                .containsExactly(
                        new FieldChange(
                                "names",
                                null,
                                List.of(
                                        Map.of(
                                                "type", "birth",
                                                "given", "Anna",
                                                "surname", "Müller",
                                                "nickname", "Annie"))),
                        new FieldChange("sex", null, "female"),
                        new FieldChange("notes", null, "Born on a farm"));
        assertThat(history.get(1).changes())
                .extracting(FieldChange::field)
                .containsExactly("names", "notes");
    }

    @Test
    void pagesByGivenNameAndSearchesAllNames() {
        this.service.createPerson(this.editor, named("Hans", "Weber"));
        this.service.createPerson(this.editor, named("Anna", "Müller"));
        this.service.createPerson(this.editor, named("Karl", "Müller"));
        this.service.createPerson(
                this.editor,
                new PersonContent(
                        List.of(
                                PersonName.of(NameType.MARRIED, "Eva", "Weber"),
                                PersonName.of(NameType.BIRTH, "Eva", "Fischer")),
                        Sex.FEMALE,
                        null));

        final CursorPage<Person> first =
                this.service.people(
                        this.editor,
                        null,
                        PageRequest.of(PersonSort.GIVEN, SortOrder.ASC, null, 3));
        final CursorPage<Person> second =
                this.service.people(
                        this.editor,
                        null,
                        PageRequest.of(PersonSort.GIVEN, SortOrder.ASC, first.next(), 3));

        assertThat(first.items())
                .extracting(p -> p.sortName(PersonSort.GIVEN))
                .containsExactly("anna, muller", "eva, weber", "hans, weber");
        assertThat(second.items())
                .extracting(p -> p.sortName(PersonSort.GIVEN))
                .containsExactly("karl, muller");
        assertThat(second.next()).isNull();
        assertThat(
                        this.service
                                .people(
                                        this.editor,
                                        "FISCH",
                                        PageRequest.of(PersonSort.GIVEN, SortOrder.ASC, null, 50))
                                .items())
                .extracting(p -> p.sortName(PersonSort.GIVEN))
                .containsExactly("eva, weber");
    }

    @Test
    void searchesFoldEveryWordInAnyName() {
        final Person ivan = this.service.createPerson(this.editor, named("Иван", "Петров"));
        final Person eva =
                this.service.createPerson(
                        this.editor,
                        new PersonContent(
                                List.of(
                                        PersonName.of(NameType.MARRIED, "Eva", "Weber"),
                                        PersonName.of(NameType.BIRTH, "Éva", "Fischer")),
                                Sex.FEMALE,
                                null));

        assertThat(this.found("petrov IVÁN")).containsExactly(ivan.id());
        assertThat(this.found("Ева")).containsExactly(eva.id());
        // Each word may be in another of the names.
        assertThat(this.found("weber fischer")).containsExactly(eva.id());
        assertThat(this.found("ivan fischer")).isEmpty();
    }

    @Test
    void sortsEitherWayAndKeepsCursorsToTheirOrder() {
        this.service.createPerson(this.editor, named("Anna", "Weber"));
        this.service.createPerson(this.editor, named("Ána", "Fischer"));
        this.service.createPerson(this.editor, named("Борис", "Петров"));

        final CursorPage<Person> first =
                this.service.people(
                        this.editor,
                        null,
                        PageRequest.of(PersonSort.GIVEN, SortOrder.DESC, null, 2));
        // Cyrillic after Latin; accents don't count.
        assertThat(first.items())
                .extracting(p -> p.sortName(PersonSort.GIVEN))
                .containsExactly("борис, петров", "anna, weber");
        assertThat(
                        this.service
                                .people(
                                        this.editor,
                                        null,
                                        PageRequest.of(
                                                PersonSort.GIVEN, SortOrder.DESC, first.next(), 2))
                                .items())
                .extracting(p -> p.sortName(PersonSort.GIVEN))
                .containsExactly("ana, fischer");
        assertThatThrownBy(() -> PageRequest.of(PersonSort.GIVEN, SortOrder.ASC, first.next(), 2))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void historiesComeInPagesAndFilters() {
        final UserId other = this.tree.user(Role.EDITOR);
        final Person created = this.service.createPerson(this.editor, named("Hans", "Weber"));
        final Person renamed =
                this.service.replacePerson(
                        this.editor, created.id(), created.version(), named("Hans", "Weber-Ott"));
        this.service.replacePerson(other, created.id(), renamed.version(), named("Hans", "Ott"));

        final CursorPage<ChangeEvent> newest =
                this.service
                        .personHistory(
                                this.editor,
                                created.id(),
                                HistoryFilter.all(),
                                PageRequest.of(ChangeSort.TIME, SortOrder.DESC, null, 2))
                        .changes();
        assertThat(newest.items())
                .extracting(ChangeEvent::actor)
                .containsExactly(other, this.editor);
        assertThat(
                        this.service
                                .personHistory(
                                        this.editor,
                                        created.id(),
                                        HistoryFilter.all(),
                                        PageRequest.of(
                                                ChangeSort.TIME, SortOrder.DESC, newest.next(), 2))
                                .changes()
                                .items())
                .extracting(ChangeEvent::kind)
                .containsExactly(ChangeKind.CREATED);
        assertThat(
                        this.service
                                .personHistory(
                                        this.editor,
                                        created.id(),
                                        new HistoryFilter(other, null, null),
                                        Requests.WHOLE_HISTORY)
                                .changes()
                                .items())
                .hasSize(1);
        // A filter that leaves nothing is an empty page, not a missing person.
        assertThat(
                        this.service
                                .personHistory(
                                        this.editor,
                                        created.id(),
                                        new HistoryFilter(UserId.newId(), null, null),
                                        Requests.WHOLE_HISTORY)
                                .changes()
                                .items())
                .isEmpty();
    }

    @Test
    void checksVersionsAccessAndExistence() {
        final Person hans = this.service.createPerson(this.editor, named("Hans", "Weber"));
        final UserId viewer = this.tree.user(Role.VIEWER);

        assertThatThrownBy(() -> this.service.createPerson(viewer, named("No", "One")))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() ->
                        this.service.replacePerson(
                                this.editor, hans.id(), hans.version() + 1, named("X", "Y")))
                .isInstanceOf(ConcurrentModificationException.class);
        assertThatThrownBy(() ->
                        this.service.deletePerson(this.editor, hans.id(), hans.version() + 1, true))
                .isInstanceOf(ConcurrentModificationException.class);
        assertThatThrownBy(() -> this.service.person(this.editor, PersonId.newId()))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() ->
                        this.service
                                .personHistory(
                                        this.editor,
                                        PersonId.newId(),
                                        HistoryFilter.all(),
                                        Requests.WHOLE_HISTORY)
                                .changes()
                                .items())
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() ->
                        this.service.people(
                                this.editor,
                                null,
                                PageRequest.of(PersonSort.GIVEN, SortOrder.ASC, null, 0)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aDisabledFeatureIsDeniedToEveryone() {
        this.tree
                .trees()
                .save(
                        new TreeSettings(
                                this.tree.trees().find().orElseThrow().id(),
                                "Smiths",
                                null,
                                Set.of(),
                                this.tree.trees().find().orElseThrow().version()));

        assertThatThrownBy(() ->
                        this.service.people(
                                this.editor,
                                null,
                                PageRequest.of(PersonSort.GIVEN, SortOrder.ASC, null, 50)))
                .isInstanceOfSatisfying(
                        AccessDeniedException.class,
                        e ->
                                assertThat(e.reason())
                                        .isEqualTo(AccessDeniedException.Reason.FEATURE_DISABLED));
    }

    @Test
    void sortsBySurnameOnRequest() {
        this.service.createPerson(this.editor, named("Hans", "Weber"));
        this.service.createPerson(this.editor, named("Anna", "Zett"));
        this.service.createPerson(this.editor, named("Karl", "Abel"));

        final CursorPage<Person> first =
                this.service.people(
                        this.editor,
                        null,
                        PageRequest.of(PersonSort.SURNAME, SortOrder.ASC, null, 2));

        assertThat(first.items())
                .extracting(p -> p.sortName(PersonSort.SURNAME))
                .containsExactly("abel, karl", "weber, hans");
        assertThat(
                        this.service
                                .people(
                                        this.editor,
                                        null,
                                        PageRequest.of(
                                                PersonSort.SURNAME, SortOrder.ASC, first.next(), 2))
                                .items())
                .extracting(p -> p.sortName(PersonSort.SURNAME))
                .containsExactly("zett, anna");
    }

    @Test
    void deletingAPersonInFamiliesAndEventsNeedsConfirmation() {
        final Person mother = this.service.createPerson(this.editor, named("Anna", "Weber"));
        final Person child = this.service.createPerson(this.editor, named("Karl", "Weber"));
        final Family family =
                this.tree
                        .familyService()
                        .createFamily(
                                this.editor,
                                new FamilyContent(
                                        List.of(mother.id()),
                                        RelationshipType.UNKNOWN,
                                        List.of(new Child(child.id(), ChildRelation.BIRTH))))
                        .value();
        final Event birth =
                this.tree
                        .eventService()
                        .createEvent(
                                this.editor,
                                new EventContent(
                                        EventType.BIRTH,
                                        null,
                                        null,
                                        null,
                                        family.id(),
                                        null,
                                        List.of(
                                                new Participant(
                                                        child.id(), ParticipantRole.PRINCIPAL),
                                                new Participant(
                                                        mother.id(), ParticipantRole.OTHER))))
                        .value();
        final List<Link> links =
                List.of(
                        new Link(EntityType.FAMILY, family.id().toString(), "partners"),
                        new Link(EntityType.EVENT, birth.id().toString(), "participants"));

        assertThatThrownBy(() ->
                        this.service.deletePerson(
                                this.editor, mother.id(), mother.version(), false))
                .isInstanceOfSatisfying(
                        HasLinksException.class, e -> assertThat(e.links()).isEqualTo(links));
        this.service.deletePerson(this.editor, mother.id(), mother.version(), true);

        assertThat(this.tree.families().find(family.id()).orElseThrow().partners()).isEmpty();
        assertThat(this.tree.events().find(birth.id()).orElseThrow().participants())
                .extracting(Participant::person)
                .containsExactly(child.id());
        assertThat(
                        this.service
                                .personHistory(
                                        this.editor,
                                        mother.id(),
                                        HistoryFilter.all(),
                                        Requests.WHOLE_HISTORY)
                                .changes()
                                .items()
                                .getLast()
                                .removedLinks())
                .isEqualTo(links);
        // A child's link is to the family's children.
        assertThatThrownBy(() ->
                        this.service.deletePerson(this.editor, child.id(), child.version(), false))
                .isInstanceOfSatisfying(
                        HasLinksException.class,
                        e ->
                                assertThat(e.links())
                                        .extracting(Link::field)
                                        .containsExactly("children", "participants"));
    }

    private List<PersonId> found(final String search) {
        return this.service
                .people(
                        this.editor,
                        search,
                        PageRequest.of(PersonSort.GIVEN, SortOrder.ASC, null, 50))
                .items()
                .stream()
                .map(Person::id)
                .toList();
    }
}
