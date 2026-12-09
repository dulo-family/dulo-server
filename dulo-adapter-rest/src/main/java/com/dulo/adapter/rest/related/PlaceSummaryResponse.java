package com.dulo.adapter.rest.related;

import com.dulo.adapter.rest.openapi.KeysOf;
import com.dulo.core.related.port.in.PlaceSummary;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.place.PlaceType;

import io.swagger.v3.oas.annotations.media.Schema;

import org.jspecify.annotations.Nullable;

import java.util.Optional;

@Schema(
        name = "PlaceSummary",
        description =
                "A place, without the coordinates. The places it lies in are among the related"
                        + " places, up to the outermost one.")
public record PlaceSummaryResponse(
        String id,
        String name,
        @KeysOf(PlaceType.class) String type,
        @Schema(description = "What kind of place it is, for the type `other` only.")
                @Nullable String customType,
        @Schema(description = "The id of the larger place it lies in.") @Nullable String enclosedBy,
        @Schema(description = RelatedResponse.DELETED_DESCRIPTION) boolean deleted) {

    static PlaceSummaryResponse from(final PlaceSummary place) {
        return new PlaceSummaryResponse(
                place.id().toString(),
                place.name(),
                place.type().key(),
                place.customType(),
                Optional.ofNullable(place.enclosedBy()).map(PlaceId::toString).orElse(null),
                place.deleted());
    }
}
