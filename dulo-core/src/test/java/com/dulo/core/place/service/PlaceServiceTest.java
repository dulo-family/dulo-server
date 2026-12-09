package com.dulo.core.place.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dulo.core.audit.port.in.HistoryFilter;
import com.dulo.core.event.port.in.ManageEventsUseCase.EventContent;
import com.dulo.core.place.port.in.ManagePlacesUseCase.PlaceContent;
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
import com.dulo.domain.place.Coordinates;
import com.dulo.domain.place.Place;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.place.PlaceSort;
import com.dulo.domain.place.PlaceType;
import com.dulo.domain.shared.ConcurrentModificationException;
import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.shared.NotFoundException;
import com.dulo.domain.shared.SortOrder;
import com.dulo.domain.user.UserId;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

class PlaceServiceTest {

    private final Genealogy tree = new Genealogy();
    private final PlaceService service = this.tree.placeService();
    private final UserId editor = this.tree.user(Role.EDITOR);

    private static PlaceContent content(final String name, final @Nullable PlaceId enclosedBy) {
        return new PlaceContent(name, PlaceType.TOWN, null, null, enclosedBy);
    }

    @Test
    void createsReadsAndReplacesPlaces() {
        final Place county =
                this.service
                        .createPlace(
                                this.editor,
                                new PlaceContent(
                                        "Kreis Mitte",
                                        PlaceType.COUNTY,
                                        null,
                                        new Coordinates(48.2, 11.5),
                                        null))
                        .value();
        final Place town =
                this.service.createPlace(this.editor, content("Dorf", county.id())).value();

        final Related<Place> read = this.service.place(this.editor, town.id());
        assertThat(read.value()).isEqualTo(town);
        assertThat(read.related().places()).containsOnlyKeys(county.id());
        final Place renamed =
                this.service
                        .replacePlace(
                                this.editor, town.id(), town.version(), content("Neudorf", null))
                        .value();
        assertThat(renamed.name()).isEqualTo("Neudorf");
        assertThat(renamed.enclosedBy()).isNull();
        assertThat(renamed.version()).isEqualTo(town.version() + 1);

        final List<ChangeEvent> history =
                this.service
                        .placeHistory(
                                this.editor, town.id(), HistoryFilter.all(), Requests.WHOLE_HISTORY)
                        .changes()
                        .items();
        assertThat(history)
                .extracting(ChangeEvent::kind)
                .containsExactly(ChangeKind.CREATED, ChangeKind.CHANGED);
        assertThat(history.getLast().changes())
                .containsExactly(
                        new FieldChange("name", "Dorf", "Neudorf"),
                        new FieldChange("enclosedBy", county.id().toString(), null));
        assertThat(
                        this.service
                                .placeHistory(
                                        this.editor,
                                        county.id(),
                                        HistoryFilter.all(),
                                        Requests.WHOLE_HISTORY)
                                .changes()
                                .items()
                                .getFirst()
                                .changes())
                .contains(
                        new FieldChange(
                                "coordinates", null, Map.of("latitude", 48.2, "longitude", 11.5)));
    }

    @Test
    void pagesAndSearchesByName() {
        for (final String name : List.of("Bergen", "Aachen", "Celle", "Berlin")) {
            this.service.createPlace(this.editor, content(name, null));
        }

        final CursorPage<Place> first =
                this.service
                        .places(
                                this.editor,
                                null,
                                null,
                                Set.of(),
                                PageRequest.of(PlaceSort.NAME, SortOrder.ASC, null, 2))
                        .value();
        final CursorPage<Place> second =
                this.service
                        .places(
                                this.editor,
                                null,
                                null,
                                Set.of(),
                                PageRequest.of(PlaceSort.NAME, SortOrder.ASC, first.next(), 2))
                        .value();

        assertThat(first.items()).extracting(Place::name).containsExactly("Aachen", "Bergen");
        assertThat(second.items()).extracting(Place::name).containsExactly("Berlin", "Celle");
        assertThat(first.total()).isEqualTo(4);
        assertThat(second.total()).isEqualTo(4);
        assertThat(second.next()).isNull();
        assertThat(
                        this.service
                                .places(
                                        this.editor,
                                        " BER ",
                                        null,
                                        Set.of(),
                                        PageRequest.of(PlaceSort.NAME, SortOrder.ASC, null, 50))
                                .value()
                                .items())
                .extracting(Place::name)
                .containsExactly("Bergen", "Berlin");
        assertThatThrownBy(() ->
                        this.service.places(
                                this.editor,
                                null,
                                null,
                                Set.of(),
                                PageRequest.of(PlaceSort.NAME, SortOrder.ASC, "nonsense!", 50)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        this.service.places(
                                this.editor,
                                "x".repeat(101),
                                null,
                                Set.of(),
                                PageRequest.of(PlaceSort.NAME, SortOrder.ASC, null, 50)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void listsThePlacesDirectlyInsideAPlace() {
        final Place mexico = this.service.createPlace(this.editor, content("México", null)).value();
        final Place jalisco =
                this.service.createPlace(this.editor, content("Jalisco", mexico.id())).value();
        final Place zapopan =
                this.service.createPlace(this.editor, content("Zapopan", jalisco.id())).value();
        final Place guadalajara =
                this.service.createPlace(this.editor, content("Guadalajara", jalisco.id())).value();
        this.service.createPlace(this.editor, content("Cementerio de Mezquitán", guadalajara.id()));
        this.service.createPlace(this.editor, content("Lyon", null));

        final CursorPage<Place> first =
                this.service
                        .places(
                                this.editor,
                                null,
                                jalisco.id(),
                                Set.of(),
                                PageRequest.of(PlaceSort.NAME, SortOrder.ASC, null, 1))
                        .value();
        final CursorPage<Place> second =
                this.service
                        .places(
                                this.editor,
                                null,
                                jalisco.id(),
                                Set.of(),
                                PageRequest.of(PlaceSort.NAME, SortOrder.ASC, first.next(), 1))
                        .value();

        assertThat(first.items()).containsExactly(guadalajara);
        assertThat(second.items()).containsExactly(zapopan);
        assertThat(second.next()).isNull();
        assertThat(
                        this.service
                                .places(
                                        this.editor,
                                        "zap",
                                        jalisco.id(),
                                        Set.of(),
                                        PageRequest.of(PlaceSort.NAME, SortOrder.ASC, null, 50))
                                .value()
                                .items())
                .containsExactly(zapopan);
        assertThat(
                        this.service
                                .places(
                                        this.editor,
                                        "zap",
                                        mexico.id(),
                                        Set.of(),
                                        PageRequest.of(PlaceSort.NAME, SortOrder.ASC, null, 50))
                                .value()
                                .items())
                .isEmpty();
    }

    @Test
    void filtersByType() {
        final Place france =
                this.service
                        .createPlace(
                                this.editor,
                                new PlaceContent("France", PlaceType.COUNTRY, null, null, null))
                        .value();
        final Place region =
                this.service
                        .createPlace(
                                this.editor,
                                new PlaceContent(
                                        "Auvergne-Rhône-Alpes",
                                        PlaceType.REGION,
                                        null,
                                        null,
                                        france.id()))
                        .value();
        this.service.createPlace(
                this.editor, new PlaceContent("Lyon", PlaceType.CITY, null, null, region.id()));
        final Place cemetery =
                this.service
                        .createPlace(
                                this.editor,
                                new PlaceContent("Loyasse", PlaceType.CEMETERY, null, null, null))
                        .value();

        final CursorPage<Place> larger =
                this.service
                        .places(
                                this.editor,
                                null,
                                null,
                                Set.of(PlaceType.REGION, PlaceType.COUNTRY),
                                PageRequest.of(PlaceSort.NAME, SortOrder.ASC, null, 50))
                        .value();

        assertThat(larger.items()).containsExactly(region, france);
        assertThat(larger.total()).isEqualTo(2);
        assertThat(
                        this.service
                                .places(
                                        this.editor,
                                        "loy",
                                        null,
                                        Set.of(PlaceType.CEMETERY),
                                        PageRequest.of(PlaceSort.NAME, SortOrder.ASC, null, 50))
                                .value()
                                .items())
                .containsExactly(cemetery);
    }

    @Test
    void enclosingPlacesMustExistAndNeverLoop() {
        final Place country = this.service.createPlace(this.editor, content("Land", null)).value();
        final Place county =
                this.service.createPlace(this.editor, content("Kreis", country.id())).value();
        final Place town =
                this.service.createPlace(this.editor, content("Stadt", county.id())).value();

        assertThatThrownBy(() ->
                        this.service.createPlace(this.editor, content("Nowhere", PlaceId.newId())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("doesn't exist");
        assertThatThrownBy(() ->
                        this.service.replacePlace(
                                this.editor,
                                country.id(),
                                country.version(),
                                content("Land", town.id())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("lie in itself");
    }

    @Test
    void deletingAPlaceWithPlacesInItNeedsConfirmation() {
        final Place county = this.service.createPlace(this.editor, content("Kreis", null)).value();
        final Place town =
                this.service.createPlace(this.editor, content("Stadt", county.id())).value();
        final List<Link> links =
                List.of(new Link(EntityType.PLACE, town.id().toString(), "enclosedBy"));

        assertThatThrownBy(() ->
                        this.service.deletePlace(this.editor, county.id(), county.version(), false))
                .isInstanceOfSatisfying(
                        HasLinksException.class, e -> assertThat(e.links()).isEqualTo(links));
        this.service.deletePlace(this.editor, county.id(), county.version(), true);

        assertThat(this.tree.places().find(county.id())).isEmpty();
        assertThat(this.service.place(this.editor, town.id()).value().enclosedBy()).isNull();
        // The unlinking and the deletion are one action, and the deletion lists the links.
        final List<ChangeEvent> last = this.tree.changes().all().subList(2, 4);
        assertThat(last)
                .extracting(ChangeEvent::kind)
                .containsExactly(ChangeKind.CHANGED, ChangeKind.DELETED);
        assertThat(last.get(0).correlationId()).isEqualTo(last.get(1).correlationId());
        assertThat(last.get(1).removedLinks()).isEqualTo(links);
        // The history outlives the place.
        assertThat(
                        this.service
                                .placeHistory(
                                        this.editor,
                                        county.id(),
                                        HistoryFilter.all(),
                                        Requests.WHOLE_HISTORY)
                                .changes()
                                .items())
                .extracting(ChangeEvent::kind)
                .containsExactly(ChangeKind.CREATED, ChangeKind.DELETED);
        assertThatThrownBy(() -> this.service.place(this.editor, county.id()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void checksVersionsAccessAndExistence() {
        final Place town = this.service.createPlace(this.editor, content("Stadt", null)).value();
        final UserId viewer = this.tree.user(Role.VIEWER);
        final UserId contributor = this.tree.user(Role.CONTRIBUTOR);

        assertThat(this.service.place(viewer, town.id()).value()).isEqualTo(town);
        assertThatThrownBy(() -> this.service.createPlace(viewer, content("No", null)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() ->
                        this.service.deletePlace(contributor, town.id(), town.version(), true))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() ->
                        this.service.replacePlace(
                                this.editor, town.id(), town.version() + 1, content("X", null)))
                .isInstanceOf(ConcurrentModificationException.class);
        assertThatThrownBy(() ->
                        this.service.deletePlace(this.editor, town.id(), town.version() + 1, true))
                .isInstanceOf(ConcurrentModificationException.class);
        assertThatThrownBy(() -> this.service.place(this.editor, PlaceId.newId()))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() ->
                        this.service
                                .placeHistory(
                                        this.editor,
                                        PlaceId.newId(),
                                        HistoryFilter.all(),
                                        Requests.WHOLE_HISTORY)
                                .changes()
                                .items())
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void deletingAPlaceWithEventsThereNeedsConfirmation() {
        final Place church = this.service.createPlace(this.editor, content("Kirche", null)).value();
        final Event wedding =
                this.tree
                        .eventService()
                        .createEvent(
                                this.editor,
                                new EventContent(
                                        EventType.MARRIAGE,
                                        null,
                                        null,
                                        church.id(),
                                        null,
                                        null,
                                        List.of()))
                        .value();

        assertThatThrownBy(() ->
                        this.service.deletePlace(this.editor, church.id(), church.version(), false))
                .isInstanceOfSatisfying(
                        HasLinksException.class,
                        e ->
                                assertThat(e.links())
                                        .containsExactly(
                                                new Link(
                                                        EntityType.EVENT,
                                                        wedding.id().toString(),
                                                        "place")));
        this.service.deletePlace(this.editor, church.id(), church.version(), true);

        assertThat(this.tree.events().find(wedding.id()).orElseThrow().place()).isNull();
    }
}
