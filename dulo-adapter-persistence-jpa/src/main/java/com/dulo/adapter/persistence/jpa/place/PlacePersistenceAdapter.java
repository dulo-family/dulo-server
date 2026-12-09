package com.dulo.adapter.persistence.jpa.place;

import com.dulo.adapter.persistence.jpa.shared.Keyset;
import com.dulo.core.place.port.out.PlaceRepository;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.place.Coordinates;
import com.dulo.domain.place.Place;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.place.PlaceSort;
import com.dulo.domain.place.PlaceType;
import com.dulo.domain.shared.ConcurrentModificationException;

import jakarta.persistence.EntityManager;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

class PlacePersistenceAdapter implements PlaceRepository {

    private final PlaceJpaRepository repository;
    private final EntityManager entityManager;

    PlacePersistenceAdapter(
            final PlaceJpaRepository repository, final EntityManager entityManager) {
        this.repository = repository;
        this.entityManager = entityManager;
    }

    private static void checkVersion(final Place place, final long actual) {
        if (place.version() != actual) {
            throw new ConcurrentModificationException("Place", place.id(), place.version(), actual);
        }
    }

    private static Place toDomain(final PlaceJpaEntity entity) {
        final Double latitude = entity.getLatitude();
        final Double longitude = entity.getLongitude();
        final String enclosedBy = entity.getEnclosedBy();
        return new Place(
                PlaceId.parse(entity.getId()),
                entity.getName(),
                PlaceType.fromKey(entity.getType())
                        .orElseThrow(() ->
                                new IllegalStateException(
                                        "Unknown place type '%s'".formatted(entity.getType()))),
                entity.getCustomType(),
                latitude == null || longitude == null ? null : new Coordinates(latitude, longitude),
                enclosedBy == null ? null : PlaceId.parse(enclosedBy),
                entity.getVersion());
    }

    @Override
    public Optional<Place> find(final PlaceId id) {
        return this.repository.findById(id.toString()).map(PlacePersistenceAdapter::toDomain);
    }

    @Override
    public PageRequest.Found<Place> find(
            final List<String> terms,
            final @Nullable PlaceId enclosedBy,
            final Set<PlaceType> types,
            final PageRequest<PlaceSort> page) {
        final Keyset keyset = new Keyset();
        if (enclosedBy != null) {
            keyset.where("p.enclosedBy = :enclosedBy", Map.of("enclosedBy", enclosedBy.toString()));
        }
        // "in" needs at least one value.
        if (!types.isEmpty()) {
            keyset.where(
                    "p.type in :types",
                    Map.of("types", types.stream().map(PlaceType::key).sorted().toList()));
        }
        for (int i = 0; i < terms.size(); i++) {
            keyset.where(
                    "p.searchKey like :term%d%s".formatted(i, Keyset.escape()),
                    Map.of("term" + i, Keyset.containing(terms.get(i))));
        }
        return new PageRequest.Found<>(
                keyset
                        .page(page, "p.sortName", key -> key, "p.id")
                        .list(
                                this.entityManager,
                                "select p from PlaceJpaEntity p",
                                PlaceJpaEntity.class)
                        .stream()
                        .map(PlacePersistenceAdapter::toDomain)
                        .toList(),
                keyset.count(this.entityManager, "select count(p) from PlaceJpaEntity p"));
    }

    @Override
    public List<Place> findEnclosedBy(final PlaceId id) {
        return this.repository.findAllByEnclosedByOrderBySortNameAscIdAsc(id.toString()).stream()
                .map(PlacePersistenceAdapter::toDomain)
                .toList();
    }

    @Override
    public Place save(final Place place) {
        final String id = place.id().toString();
        final PlaceJpaEntity entity =
                this.repository
                        .findById(id)
                        .map(existing -> {
                            checkVersion(place, existing.getVersion());
                            return existing;
                        })
                        .orElseGet(() -> {
                            checkVersion(place, 0L);
                            return new PlaceJpaEntity(id);
                        });
        final Coordinates coordinates = place.coordinates();
        final PlaceId enclosedBy = place.enclosedBy();
        entity.setName(place.name());
        entity.setSortName(place.sortName());
        entity.setSearchKey(place.searchKey());
        entity.setType(place.type().key());
        entity.setCustomType(place.customType());
        entity.setCoordinates(
                coordinates == null ? null : coordinates.latitude(),
                coordinates == null ? null : coordinates.longitude());
        entity.setEnclosedBy(enclosedBy == null ? null : enclosedBy.toString());
        return toDomain(this.repository.saveAndFlush(entity));
    }

    @Override
    public void delete(final Place place) {
        final PlaceJpaEntity entity =
                this.repository
                        .findById(place.id().toString())
                        .orElseThrow(() ->
                                new ConcurrentModificationException(
                                        "Place", place.id(), place.version(), -1));
        checkVersion(place, entity.getVersion());
        this.repository.delete(entity);
        this.repository.flush();
    }
}
