package com.dulo.adapter.rest.related;

import com.dulo.adapter.rest.openapi.KeysOf;
import com.dulo.core.related.port.in.FamilySummary;
import com.dulo.domain.family.RelationshipType;
import com.dulo.domain.person.PersonId;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(
        name = "FamilySummary",
        description = "A family, without the children. Its partners are among the related people.")
public record FamilySummaryResponse(
        String id,
        @Schema(description = "The partners' person ids.") List<String> partners,
        @KeysOf(RelationshipType.class) String relationshipType,
        @Schema(description = RelatedResponse.DELETED_DESCRIPTION) boolean deleted) {

    static FamilySummaryResponse from(final FamilySummary family) {
        return new FamilySummaryResponse(
                family.id().toString(),
                family.partners().stream().map(PersonId::toString).toList(),
                family.relationshipType().key(),
                family.deleted());
    }
}
