package com.dulo.core.place.port.out;

import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.place.Place;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.place.PlaceSort;
import com.dulo.domain.place.PlaceType;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Stores the places of the tree. */
public interface PlaceRepository {

    Optional<Place> find(PlaceId id);

    /**
     * Places sorted by {@link Place#sortName()}, then by id, in the page's order, read with its
     * {@link PageRequest#readLimit()}, and how many match on all pages.
     *
     * @param terms folded words that must each be in the place's {@link Place#searchKey()}; none
     *     for all
     * @param enclosedBy only the places that lie directly in this place, or null for all
     * @param types only places of these types; empty for all
     */
    PageRequest.Found<Place> find(
            List<String> terms,
            @Nullable PlaceId enclosedBy,
            Set<PlaceType> types,
            PageRequest<PlaceSort> page);

    /** The places that lie directly in the place, sorted like {@link #find}. */
    List<Place> findEnclosedBy(PlaceId id);

    /**
     * Inserts a new place or updates an existing one.
     *
     * @return the stored place with its new version
     * @throws com.dulo.domain.shared.ConcurrentModificationException if {@code place.version()} is
     *     stale
     */
    Place save(Place place);

    /**
     * @throws com.dulo.domain.shared.ConcurrentModificationException if {@code place.version()} is
     *     stale
     */
    void delete(Place place);
}
