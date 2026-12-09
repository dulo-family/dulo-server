package com.dulo.adapter.rest.place;

import com.dulo.adapter.rest.openapi.KeysOf;
import com.dulo.adapter.rest.request.RequestBodies;
import com.dulo.core.place.port.in.ManagePlacesUseCase.PlaceContent;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.place.PlaceType;

import io.swagger.v3.oas.annotations.media.Schema;

import org.jspecify.annotations.Nullable;

/** Everything about a place; a change replaces all of it. */
record PlaceRequest(
        @Schema(example = "Plovdiv") String name,
        @KeysOf(PlaceType.class) String type,
        @Schema(
                        description =
                                "What kind of place it is, for the type `other` only, such as a"
                                        + " historical district.")
                @Nullable String customType,
        @Nullable CoordinatesBody coordinates,
        @Schema(description = "The id of the larger place it lies in.")
                @Nullable String enclosedBy) {

    /**
     * @throws IllegalArgumentException for missing or invalid values
     */
    PlaceContent toContent() {
        RequestBodies.requirePresent("'name' and 'type' are required", this.name, this.type);
        return new PlaceContent(
                this.name,
                PlaceType.fromKey(this.type)
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Unknown place type '%s'".formatted(this.type))),
                this.customType,
                this.coordinates == null ? null : this.coordinates.toCoordinates(),
                this.enclosedBy == null ? null : PlaceId.parse(this.enclosedBy));
    }
}
