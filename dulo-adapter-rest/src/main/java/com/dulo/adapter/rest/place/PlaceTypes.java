package com.dulo.adapter.rest.place;

import com.dulo.domain.place.PlaceType;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;

/** Reads place types from requests. */
final class PlaceTypes {

    private PlaceTypes() {}

    /**
     * @return the types; empty for none
     * @throws IllegalArgumentException for an unknown type
     */
    static Set<PlaceType> parse(final Collection<String> keys) {
        final Set<PlaceType> types = EnumSet.noneOf(PlaceType.class);
        for (final String key : keys) {
            types.add(
                    PlaceType.fromKey(key)
                            .orElseThrow(() ->
                                    new IllegalArgumentException(
                                            "Unknown place type '%s'".formatted(key))));
        }
        return types;
    }
}
