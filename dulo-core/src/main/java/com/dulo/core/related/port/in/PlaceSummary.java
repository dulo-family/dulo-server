package com.dulo.core.related.port.in;

import com.dulo.domain.place.Place;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.place.PlaceType;

import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * A place, without the coordinates.
 *
 * @param customType what kind of place it is, for other places only
 * @param enclosedBy the larger place it lies in
 * @param deleted whether the place is deleted: the summary then shows its last state
 */
public record PlaceSummary(
        PlaceId id,
        String name,
        PlaceType type,
        @Nullable String customType,
        @Nullable PlaceId enclosedBy,
        boolean deleted) {

    public PlaceSummary {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
    }

    public static PlaceSummary of(final Place place) {
        return new PlaceSummary(
                place.id(),
                place.name(),
                place.type(),
                place.customType(),
                place.enclosedBy(),
                false);
    }

    /** A deleted place, in its last state. */
    public static PlaceSummary deleted(final Place place) {
        return new PlaceSummary(
                place.id(),
                place.name(),
                place.type(),
                place.customType(),
                place.enclosedBy(),
                true);
    }
}
