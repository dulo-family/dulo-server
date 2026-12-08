package com.dulo.core.related.port.in;

import com.dulo.domain.place.Place;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.place.PlaceType;

import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * A place, without the coordinates.
 *
 * @param enclosedBy the larger place it lies in
 */
public record PlaceSummary(PlaceId id, String name, PlaceType type, @Nullable PlaceId enclosedBy) {

    public PlaceSummary {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
    }

    public static PlaceSummary of(final Place place) {
        return new PlaceSummary(place.id(), place.name(), place.type(), place.enclosedBy());
    }
}
