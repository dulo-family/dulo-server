package com.dulo.core.related.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.dulo.core.access.service.Grant;
import com.dulo.core.audit.port.in.HistoryFilter;
import com.dulo.core.audit.port.in.HistoryPage;
import com.dulo.core.event.port.in.ManageEventsUseCase.EventContent;
import com.dulo.core.event.service.EventService;
import com.dulo.core.family.port.in.ManageFamiliesUseCase.FamilyContent;
import com.dulo.core.family.service.FamilyService;
import com.dulo.core.person.port.in.ManagePeopleUseCase.PersonContent;
import com.dulo.core.person.service.PersonService;
import com.dulo.core.place.port.in.ManagePlacesUseCase.PlaceContent;
import com.dulo.core.place.service.PlaceService;
import com.dulo.core.related.port.in.EventSummary;
import com.dulo.core.related.port.in.FamilySummary;
import com.dulo.core.related.port.in.PersonSummary;
import com.dulo.core.related.port.in.PlaceSummary;
import com.dulo.core.related.port.in.UserSummary;
import com.dulo.core.testing.Genealogy;
import com.dulo.core.testing.Requests;
import com.dulo.domain.access.Role;
import com.dulo.domain.event.Event;
import com.dulo.domain.event.EventType;
import com.dulo.domain.event.Participant;
import com.dulo.domain.event.ParticipantRole;
import com.dulo.domain.family.Family;
import com.dulo.domain.family.RelationshipType;
import com.dulo.domain.feature.Feature;
import com.dulo.domain.person.NameType;
import com.dulo.domain.person.Person;
import com.dulo.domain.person.PersonName;
import com.dulo.domain.person.Sex;
import com.dulo.domain.place.Place;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.place.PlaceType;
import com.dulo.domain.user.Actor;
import com.dulo.domain.user.UserId;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

class HistoryRelatedReaderTest {

    private final Genealogy tree = new Genealogy();
    private final UserId editor = this.tree.user(Role.EDITOR);
    private final PersonService people = this.tree.personService();
    private final PlaceService places = this.tree.placeService();
    private final FamilyService families = this.tree.familyService();
    private final EventService events = this.tree.eventService();
    private final Person francois = this.person("François", "Dubois", Sex.MALE);
    private final Person jurgen = this.person("Jürgen", "Müller", Sex.MALE);

    private Person person(final String given, final String surname, final Sex sex) {
        return this.people.createPerson(
                this.editor,
                new PersonContent(
                        List.of(PersonName.of(NameType.BIRTH, given, surname)), sex, null));
    }

    private Place place(final String name, final PlaceType type, final @Nullable PlaceId in) {
        return this.places
                .createPlace(this.editor, new PlaceContent(name, type, null, null, in))
                .value();
    }

    private Family couple(final Person one, final Person other) {
        return this.families
                .createFamily(
                        this.editor,
                        new FamilyContent(
                                List.of(one.id(), other.id()), RelationshipType.MARRIED, List.of()))
                .value();
    }

    private void delete(final Person person) {
        this.people.deletePerson(this.editor, person.id(), person.version(), true);
    }

    private HistoryPage familyHistory(final Family family) {
        return this.families.familyHistory(
                this.editor, family.id(), HistoryFilter.all(), Requests.WHOLE_HISTORY);
    }

    @Test
    void namesTheActorsTheRecordsAndTheRecordsInTheChanges() {
        final Family family = this.couple(this.francois, this.jurgen);
        this.delete(this.jurgen);

        // Created with both partners, then changed when Jürgen was deleted.
        final HistoryPage page = this.familyHistory(family);

        assertThat(page.changes().items()).hasSize(2);
        assertThat(page.users()).containsOnlyKeys(this.editor);
        assertThat(page.users().get(this.editor))
                .isEqualTo(new UserSummary(this.editor, null, false));
        assertThat(page.related().families().get(family.id()))
                .isEqualTo(
                        new FamilySummary(
                                family.id(),
                                List.of(this.francois.id()),
                                RelationshipType.MARRIED,
                                false));
        assertThat(page.related().people().get(this.francois.id()))
                .isEqualTo(PersonSummary.of(this.francois, null, null));
        // The deleted partner, named only in the changes, in their last state.
        assertThat(page.related().people().get(this.jurgen.id()))
                .isEqualTo(PersonSummary.deleted(this.jurgen));
        assertThat(page.trees()).isEmpty();
    }

    @Test
    void namesTheLinksADeletionRemoved() {
        final Family family = this.couple(this.francois, this.jurgen);
        this.delete(this.jurgen);

        final HistoryPage page =
                this.people.personHistory(
                        this.editor, this.jurgen.id(), HistoryFilter.all(), Requests.WHOLE_HISTORY);

        assertThat(page.related().people().get(this.jurgen.id()).deleted()).isTrue();
        assertThat(page.related().families()).containsOnlyKeys(family.id());
        // With the family come its partners.
        assertThat(page.related().people()).containsOnlyKeys(this.jurgen.id(), this.francois.id());
    }

    @Test
    void followsDeletedRecordsToTheDeletedRecordsTheyLinkTo() {
        final Place france = this.place("France", PlaceType.COUNTRY, null);
        final Place bretagne = this.place("Bretagne", PlaceType.REGION, france.id());
        final Place rennes = this.place("Rennes", PlaceType.CITY, bretagne.id());
        this.places.deletePlace(this.editor, rennes.id(), rennes.version(), false);
        this.places.deletePlace(this.editor, bretagne.id(), bretagne.version(), false);
        final Family family = this.couple(this.francois, this.jurgen);
        this.families.deleteFamily(this.editor, family.id(), family.version(), false);
        this.delete(this.jurgen);

        final HistoryPage city =
                this.places.placeHistory(
                        this.editor, rennes.id(), HistoryFilter.all(), Requests.WHOLE_HISTORY);
        final HistoryPage couple = this.familyHistory(family);

        assertThat(city.related().places())
                .containsOnlyKeys(rennes.id(), bretagne.id(), france.id());
        assertThat(city.related().places().get(rennes.id()))
                .isEqualTo(PlaceSummary.deleted(rennes));
        assertThat(city.related().places().get(bretagne.id()))
                .isEqualTo(PlaceSummary.deleted(bretagne));
        assertThat(city.related().places().get(france.id())).isEqualTo(PlaceSummary.of(france));
        assertThat(couple.related().families().get(family.id()))
                .isEqualTo(FamilySummary.deleted(family));
        assertThat(couple.related().people().get(this.francois.id()).deleted()).isFalse();
        assertThat(couple.related().people().get(this.jurgen.id()).deleted()).isTrue();
    }

    @Test
    void namesTheParticipantsAndThePlaceOfADeletedEvent() {
        final Place paris = this.place("Paris", PlaceType.CITY, null);
        final Event baptism =
                this.events
                        .createEvent(
                                this.editor,
                                new EventContent(
                                        EventType.BAPTISM,
                                        null,
                                        null,
                                        paris.id(),
                                        null,
                                        null,
                                        List.of(
                                                new Participant(
                                                        this.francois.id(),
                                                        ParticipantRole.PRINCIPAL))))
                        .value();
        this.events.deleteEvent(this.editor, baptism.id(), baptism.version());

        final HistoryPage page =
                this.events.eventHistory(
                        this.editor, baptism.id(), HistoryFilter.all(), Requests.WHOLE_HISTORY);

        assertThat(page.related().events().get(baptism.id()))
                .isEqualTo(EventSummary.deleted(baptism));
        assertThat(page.related().places()).containsOnlyKeys(paris.id());
        assertThat(page.related().people()).containsOnlyKeys(this.francois.id());
    }

    @Test
    void leavesOutWhatTheCallerMayNotView() {
        final Family family = this.couple(this.francois, this.jurgen);
        this.delete(this.jurgen);
        final Grant familiesOnly =
                new Grant(
                        new Actor(this.editor, false, Role.VIEWER.permissions()),
                        Set.of(Feature.FAMILIES));

        final HistoryPage page =
                this.tree.historyRelated().page(familiesOnly, this.familyHistory(family).changes());

        assertThat(page.related().families()).containsOnlyKeys(family.id());
        assertThat(page.related().people()).isEmpty();
        // Who made the changes is shown to everyone who may read them.
        assertThat(page.users()).containsOnlyKeys(this.editor);
    }
}
