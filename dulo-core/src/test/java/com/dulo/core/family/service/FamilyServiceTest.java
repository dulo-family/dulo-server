package com.dulo.core.family.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dulo.core.audit.port.in.HistoryFilter;
import com.dulo.core.event.port.in.ManageEventsUseCase.EventContent;
import com.dulo.core.family.port.in.ManageFamiliesUseCase.FamilyContent;
import com.dulo.core.person.port.in.ManagePeopleUseCase.PersonContent;
import com.dulo.core.related.port.in.Related;
import com.dulo.core.shared.port.in.HasLinksException;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.core.testing.Genealogy;
import com.dulo.core.testing.Requests;
import com.dulo.domain.access.AccessDeniedException;
import com.dulo.domain.access.Role;
import com.dulo.domain.audit.ChangeEvent;
import com.dulo.domain.audit.ChangeKind;
import com.dulo.domain.audit.EntityType;
import com.dulo.domain.audit.FieldChange;
import com.dulo.domain.audit.Link;
import com.dulo.domain.event.Event;
import com.dulo.domain.event.EventType;
import com.dulo.domain.family.Child;
import com.dulo.domain.family.ChildRelation;
import com.dulo.domain.family.Family;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.family.FamilySort;
import com.dulo.domain.family.RelationshipType;
import com.dulo.domain.person.NameType;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.person.PersonName;
import com.dulo.domain.person.Sex;
import com.dulo.domain.shared.ConcurrentModificationException;
import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.shared.NotFoundException;
import com.dulo.domain.shared.SortOrder;
import com.dulo.domain.user.UserId;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

class FamilyServiceTest {

    private final Genealogy tree = new Genealogy();
    private final FamilyService service = this.tree.familyService();
    private final UserId editor = this.tree.user(Role.EDITOR);
    private final PersonId mother = this.person();
    private final PersonId father = this.person();
    private final PersonId child = this.person();

    private PersonId person() {
        return this.tree
                .personService()
                .createPerson(this.editor, new PersonContent(List.of(), Sex.UNKNOWN, null))
                .id();
    }

    private PersonId named(final String given, final String surname) {
        return this.tree
                .personService()
                .createPerson(
                        this.editor,
                        new PersonContent(
                                List.of(PersonName.of(NameType.BIRTH, given, surname)),
                                Sex.UNKNOWN,
                                null))
                .id();
    }

    private List<FamilyId> search(final @Nullable String search, final @Nullable PersonId member) {
        return this.service
                .families(
                        this.editor,
                        search,
                        member,
                        PageRequest.of(FamilySort.CREATED, SortOrder.ASC, null, 50))
                .value()
                .items()
                .stream()
                .map(Family::id)
                .toList();
    }

    private FamilyContent parentsWithChild() {
        return new FamilyContent(
                List.of(this.mother, this.father),
                RelationshipType.MARRIED,
                List.of(new Child(this.child, ChildRelation.BIRTH)));
    }

    @Test
    void createsReadsReplacesAndListsFamilies() {
        final Family family =
                this.service.createFamily(this.editor, this.parentsWithChild()).value();
        final Family other =
                this.service
                        .createFamily(
                                this.editor,
                                new FamilyContent(
                                        List.of(this.father), RelationshipType.UNKNOWN, List.of()))
                        .value();

        final Related<Family> read = this.service.family(this.editor, family.id());
        assertThat(read.value()).isEqualTo(family);
        assertThat(read.related().people()).containsOnlyKeys(this.mother, this.father, this.child);
        final Family changed =
                this.service
                        .replaceFamily(
                                this.editor,
                                family.id(),
                                family.version(),
                                new FamilyContent(
                                        List.of(this.mother),
                                        RelationshipType.PARTNERS,
                                        List.of(new Child(this.child, ChildRelation.ADOPTED))))
                        .value();
        assertThat(changed.version()).isEqualTo(1);
        assertThat(
                        this.service
                                .familyHistory(
                                        this.editor,
                                        family.id(),
                                        HistoryFilter.all(),
                                        Requests.WHOLE_HISTORY)
                                .changes()
                                .items()
                                .getLast()
                                .changes())
                .containsExactly(
                        new FieldChange(
                                "partners",
                                List.of(this.mother.toString(), this.father.toString()),
                                List.of(this.mother.toString())),
                        new FieldChange("relationshipType", "married", "partners"),
                        new FieldChange(
                                "children",
                                List.of(
                                        Map.of(
                                                "person",
                                                this.child.toString(),
                                                "relation",
                                                "birth")),
                                List.of(
                                        Map.of(
                                                "person",
                                                this.child.toString(),
                                                "relation",
                                                "adopted"))));

        // Ids order families only to the millisecond, so either may come first.
        final CursorPage<Family> first =
                this.service
                        .families(
                                this.editor,
                                null,
                                null,
                                PageRequest.of(FamilySort.CREATED, SortOrder.ASC, null, 1))
                        .value();
        final CursorPage<Family> second =
                this.service
                        .families(
                                this.editor,
                                null,
                                null,
                                PageRequest.of(FamilySort.CREATED, SortOrder.ASC, first.next(), 1))
                        .value();
        assertThat(List.of(first.items().getFirst().id(), second.items().getFirst().id()))
                .containsExactlyInAnyOrder(family.id(), other.id());
        assertThat(second.next()).isNull();
        assertThat(
                        this.service
                                .families(
                                        this.editor,
                                        null,
                                        null,
                                        PageRequest.of(
                                                FamilySort.CREATED, SortOrder.DESC, null, 50))
                                .value()
                                .items())
                .containsExactly(second.items().getFirst(), first.items().getFirst());
        assertThatThrownBy(
                        () -> PageRequest.of(FamilySort.CREATED, SortOrder.DESC, first.next(), 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(
                        this.service
                                .families(
                                        this.editor,
                                        null,
                                        this.mother,
                                        PageRequest.of(FamilySort.CREATED, SortOrder.ASC, null, 50))
                                .value()
                                .items())
                .extracting(Family::id)
                .containsExactly(family.id());
    }

    @Test
    void searchesTheNamesOfPartners() {
        final PersonId lucia = this.named("Lucía", "Hernández");
        final PersonId francois = this.named("François", "Dubois");
        final PersonId ivan = this.named("Иван", "Петров");
        final PersonId jurgen = this.named("Jürgen", "Müller");
        final Family couple =
                this.service
                        .createFamily(
                                this.editor,
                                new FamilyContent(
                                        List.of(lucia, francois),
                                        RelationshipType.MARRIED,
                                        List.of(new Child(ivan, ChildRelation.ADOPTED))))
                        .value();
        final Family single =
                this.service
                        .createFamily(
                                this.editor,
                                new FamilyContent(
                                        List.of(jurgen), RelationshipType.UNKNOWN, List.of()))
                        .value();

        // Each word may match another partner; children don't count.
        assertThat(this.search("LUCIA françois", null)).containsExactly(couple.id());
        assertThat(this.search("ivan", null)).isEmpty();
        assertThat(this.search(null, ivan)).containsExactly(couple.id());
        assertThat(this.search("muller", null)).containsExactly(single.id());
        assertThat(this.search("lucia muller", null)).isEmpty();
        assertThat(this.search("hernandez", jurgen)).isEmpty();
        assertThat(this.search(null, jurgen)).containsExactly(single.id());
        assertThatThrownBy(() -> this.search("x".repeat(101), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void membersMustExist() {
        assertThatThrownBy(() ->
                        this.service.createFamily(
                                this.editor,
                                new FamilyContent(
                                        List.of(PersonId.newId()),
                                        RelationshipType.MARRIED,
                                        List.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("person");
    }

    @Test
    void deletingAFamilyWithEventsNeedsConfirmation() {
        final Family family =
                this.service.createFamily(this.editor, this.parentsWithChild()).value();
        final Event wedding =
                this.tree
                        .eventService()
                        .createEvent(
                                this.editor,
                                new EventContent(
                                        EventType.MARRIAGE,
                                        null,
                                        null,
                                        null,
                                        family.id(),
                                        null,
                                        List.of()))
                        .value();
        final List<Link> links =
                List.of(new Link(EntityType.EVENT, wedding.id().toString(), "family"));

        assertThatThrownBy(() ->
                        this.service.deleteFamily(
                                this.editor, family.id(), family.version(), false))
                .isInstanceOfSatisfying(
                        HasLinksException.class, e -> assertThat(e.links()).isEqualTo(links));
        this.service.deleteFamily(this.editor, family.id(), family.version(), true);

        assertThat(this.tree.events().find(wedding.id()).orElseThrow().family()).isNull();
        // The people stay.
        assertThat(this.tree.people().find(this.mother)).isPresent();
        assertThat(
                        this.service
                                .familyHistory(
                                        this.editor,
                                        family.id(),
                                        HistoryFilter.all(),
                                        Requests.WHOLE_HISTORY)
                                .changes()
                                .items())
                .extracting(ChangeEvent::kind)
                .containsExactly(ChangeKind.CREATED, ChangeKind.DELETED);
        assertThatThrownBy(() -> this.service.family(this.editor, family.id()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void checksVersionsAccessAndExistence() {
        final Family family =
                this.service.createFamily(this.editor, this.parentsWithChild()).value();
        final UserId viewer = this.tree.user(Role.VIEWER);

        assertThatThrownBy(() -> this.service.createFamily(viewer, this.parentsWithChild()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() ->
                        this.service.replaceFamily(
                                this.editor, family.id(), 5, this.parentsWithChild()))
                .isInstanceOf(ConcurrentModificationException.class);
        assertThatThrownBy(() -> this.service.deleteFamily(this.editor, family.id(), 5, true))
                .isInstanceOf(ConcurrentModificationException.class);
        assertThatThrownBy(() -> this.service.family(this.editor, FamilyId.newId()))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() ->
                        this.service
                                .familyHistory(
                                        this.editor,
                                        FamilyId.newId(),
                                        HistoryFilter.all(),
                                        Requests.WHOLE_HISTORY)
                                .changes()
                                .items())
                .isInstanceOf(NotFoundException.class);
    }
}
