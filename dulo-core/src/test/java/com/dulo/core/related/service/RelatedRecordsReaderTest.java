package com.dulo.core.related.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.dulo.core.access.service.Grant;
import com.dulo.core.related.port.in.EventSummary;
import com.dulo.core.related.port.in.PersonSummary;
import com.dulo.core.related.port.in.RecordIds;
import com.dulo.core.related.port.in.Related;
import com.dulo.core.related.port.in.RelatedRecords;
import com.dulo.core.testing.Genealogy;
import com.dulo.domain.access.Role;
import com.dulo.domain.audit.EntityType;
import com.dulo.domain.audit.Link;
import com.dulo.domain.date.DateModifier;
import com.dulo.domain.date.GenealogicalDate;
import com.dulo.domain.date.PartialDate;
import com.dulo.domain.event.Event;
import com.dulo.domain.event.EventType;
import com.dulo.domain.event.Participant;
import com.dulo.domain.event.ParticipantRole;
import com.dulo.domain.family.Child;
import com.dulo.domain.family.ChildRelation;
import com.dulo.domain.family.Family;
import com.dulo.domain.family.RelationshipType;
import com.dulo.domain.feature.Feature;
import com.dulo.domain.person.NameType;
import com.dulo.domain.person.Person;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.person.PersonName;
import com.dulo.domain.person.Sex;
import com.dulo.domain.place.Place;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.place.PlaceType;
import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.user.Actor;
import com.dulo.domain.user.UserId;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

class RelatedRecordsReaderTest {

    private final Genealogy tree = new Genealogy();
    private final RelatedRecordsReader reader = this.tree.relatedRecords();
    private final Grant viewer =
            grant(Feature.EVENTS, Feature.FAMILIES, Feature.PEOPLE, Feature.PLACES);
    private final Person lucia = this.person("Lucía", "Hernández", Sex.FEMALE);
    private final Person diego = this.person("Diego", "Ramírez", Sex.MALE);
    private final Person sofia = this.person("Sofía", "Ramírez", Sex.FEMALE);
    private final Place mexico = this.place("Mexico", PlaceType.COUNTRY, null);
    private final Place jalisco = this.place("Jalisco", PlaceType.REGION, this.mexico.id());
    private final Place guadalajara = this.place("Guadalajara", PlaceType.CITY, this.jalisco.id());
    private final Family family =
            this.tree
                    .families()
                    .save(
                            Family.create(
                                    List.of(this.lucia.id(), this.diego.id()),
                                    RelationshipType.MARRIED,
                                    List.of(new Child(this.sofia.id(), ChildRelation.BIRTH))));

    /** A viewer who may view the features. */
    private static Grant grant(final Feature... viewable) {
        return new Grant(
                new Actor(UserId.newId(), false, Role.VIEWER.permissions()), Set.of(viewable));
    }

    private static GenealogicalDate year(final int year) {
        return GenealogicalDate.exact(new PartialDate(year, null, null));
    }

    private Person person(final String given, final String surname, final Sex sex) {
        return this.tree
                .people()
                .save(
                        Person.create(
                                List.of(PersonName.of(NameType.BIRTH, given, surname)), sex, null));
    }

    private Place place(final String name, final PlaceType type, final @Nullable PlaceId in) {
        return this.tree.places().save(Place.create(name, type, null, null, in));
    }

    private Event event(
            final EventType type, final @Nullable GenealogicalDate date, final Participant... who) {
        return this.tree
                .events()
                .save(Event.create(type, null, date, null, null, null, List.of(who)));
    }

    @Test
    void summarizesWhatAnEventLinksTo() {
        final Event marriage =
                this.tree
                        .events()
                        .save(
                                Event.create(
                                        EventType.MARRIAGE,
                                        null,
                                        year(1912),
                                        this.guadalajara.id(),
                                        this.family.id(),
                                        "A long description",
                                        List.of(
                                                new Participant(
                                                        this.lucia.id(), ParticipantRole.PRINCIPAL),
                                                new Participant(
                                                        this.sofia.id(),
                                                        ParticipantRole.WITNESS))));

        final RelatedRecords related =
                this.reader.summarize(this.viewer, RecordIds.linkedFrom(marriage));

        // The family brings its partners, but not its children.
        assertThat(related.people().keySet())
                .containsExactlyInAnyOrder(this.lucia.id(), this.sofia.id(), this.diego.id());
        assertThat(related.people().get(this.lucia.id()).names()).isEqualTo(this.lucia.names());
        assertThat(related.families().get(this.family.id()).partners())
                .containsExactly(this.lucia.id(), this.diego.id());
        assertThat(related.families().get(this.family.id()).relationshipType())
                .isEqualTo(RelationshipType.MARRIED);
        // The whole chain of enclosing places.
        assertThat(related.places().keySet())
                .containsExactlyInAnyOrder(
                        this.guadalajara.id(), this.jalisco.id(), this.mexico.id());
        assertThat(related.places().get(this.jalisco.id()).enclosedBy())
                .isEqualTo(this.mexico.id());
        assertThat(related.events()).isEmpty();
    }

    @Test
    void namesTheEventsAndTheirParticipantsThatLinksComeFrom() {
        final Event birth =
                this.event(
                        EventType.BIRTH,
                        year(1890),
                        new Participant(this.lucia.id(), ParticipantRole.PRINCIPAL));
        final List<Link> links =
                List.of(
                        new Link(EntityType.EVENT, birth.id().toString(), "participants"),
                        new Link(EntityType.FAMILY, this.family.id().toString(), "partners"),
                        new Link(EntityType.USER, UserId.newId().toString(), "roles"));

        final RelatedRecords related = this.reader.summarize(this.viewer, RecordIds.namedIn(links));

        assertThat(related.events()).containsExactly(Map.entry(birth.id(), EventSummary.of(birth)));
        assertThat(related.families()).containsOnlyKeys(this.family.id());
        assertThat(related.people()).containsOnlyKeys(this.lucia.id(), this.diego.id());
    }

    @Test
    void birthAndDeathAreTheEarliestDatedOnesThePersonIsPrincipalIn() {
        final GenealogicalDate about1890 =
                new GenealogicalDate(
                        DateModifier.ABOUT, new PartialDate(1890, null, null), null, null);
        final Participant luciaPrincipal =
                new Participant(this.lucia.id(), ParticipantRole.PRINCIPAL);
        this.event(EventType.BIRTH, year(1891), luciaPrincipal);
        this.event(EventType.BIRTH, about1890, luciaPrincipal);
        this.event(EventType.BIRTH, null, luciaPrincipal);
        this.event(
                EventType.BIRTH,
                year(1850),
                new Participant(this.lucia.id(), ParticipantRole.OTHER),
                new Participant(this.sofia.id(), ParticipantRole.PRINCIPAL));
        this.event(EventType.BAPTISM, year(1800), luciaPrincipal);
        // A date that is only text sorts after every other date.
        this.event(
                EventType.DEATH,
                new GenealogicalDate(DateModifier.EXACT, null, null, "after the flood"),
                luciaPrincipal);
        this.event(EventType.DEATH, year(1950), luciaPrincipal);

        final RelatedRecords related =
                this.reader.summarize(
                        this.viewer,
                        new RecordIds(
                                Set.of(this.lucia.id(), this.diego.id(), this.sofia.id()),
                                Set.of(),
                                Set.of(),
                                Set.of()));

        final PersonSummary summary = related.people().get(this.lucia.id());
        assertThat(summary.sex()).isEqualTo(Sex.FEMALE);
        assertThat(summary.birth()).isEqualTo(about1890);
        assertThat(summary.death()).isEqualTo(year(1950));
        assertThat(related.people().get(this.sofia.id()).birth()).isEqualTo(year(1850));
        assertThat(related.people().get(this.diego.id()).birth()).isNull();
        assertThat(related.people().get(this.diego.id()).death()).isNull();
    }

    @Test
    void leavesOutTheTypesWhoseFeatureIsOff() {
        this.event(
                EventType.BIRTH,
                year(1890),
                new Participant(this.lucia.id(), ParticipantRole.PRINCIPAL));
        final RecordIds ids =
                new RecordIds(
                        Set.of(this.lucia.id()),
                        Set.of(this.family.id()),
                        Set.of(this.jalisco.id()),
                        Set.of());

        final RelatedRecords related =
                this.reader.summarize(grant(Feature.PEOPLE, Feature.PLACES), ids);

        // Without families their partners aren't named, and without events there are no dates.
        assertThat(related.people()).containsOnlyKeys(this.lucia.id());
        assertThat(related.people().get(this.lucia.id()).birth()).isNull();
        assertThat(related.families()).isEmpty();
        assertThat(related.places()).containsOnlyKeys(this.jalisco.id(), this.mexico.id());
    }

    @Test
    void leavesOutWhatTheCallerMayNotView() {
        assertThat(this.reader.summarize(grant(), RecordIds.linkedFrom(this.family)))
                .isEqualTo(RelatedRecords.none());
        assertThat(
                        this.reader.summarize(
                                grant(Feature.EVENTS, Feature.FAMILIES),
                                RecordIds.linkedFrom(this.family)))
                .isEqualTo(RelatedRecords.none());
    }

    @Test
    void readsNothingForNoRecords() {
        final RelatedRecordsReader failing =
                new RelatedRecordsReader((ids, _, _) -> {
                    throw new AssertionError("Read " + ids);
                });

        assertThat(failing.summarize(this.viewer, RecordIds.none()))
                .isEqualTo(RelatedRecords.none());
        assertThat(failing.summarize(grant(Feature.PEOPLE), RecordIds.linkedFrom(this.mexico)))
                .isEqualTo(RelatedRecords.none());
    }

    @Test
    void wrapsTheValueAndThePage() {
        final CursorPage<Place> page = new CursorPage<>(List.of(this.jalisco), null, 1);

        final Related<CursorPage<Place>> related =
                this.reader.withPage(this.viewer, page, RecordIds::linkedFrom);

        assertThat(related.value()).isSameAs(page);
        assertThat(related.related().places()).containsOnlyKeys(this.mexico.id());
    }

    @Test
    void skipsMissingRecordsAndEndsLoopsOfPlaces() {
        final Place a = this.place("A", PlaceType.OTHER, null);
        final Place b = this.place("B", PlaceType.OTHER, a.id());
        this.tree.places().save(a.enclosedIn(b.id()));

        final RelatedRecords related =
                this.reader.summarize(
                        this.viewer,
                        new RecordIds(
                                Set.of(PersonId.newId()),
                                Set.of(),
                                Set.of(a.id(), PlaceId.newId()),
                                Set.of()));

        assertThat(related.people()).isEmpty();
        assertThat(related.places()).containsOnlyKeys(a.id(), b.id());
    }
}
