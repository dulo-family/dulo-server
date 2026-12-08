package com.dulo.adapter.rest.related;

import com.dulo.adapter.rest.genealogy.DateBody;
import com.dulo.adapter.rest.genealogy.ParticipantBody;
import com.dulo.adapter.rest.openapi.KeysOf;
import com.dulo.core.related.port.in.EventSummary;
import com.dulo.domain.event.EventType;

import io.swagger.v3.oas.annotations.media.Schema;

import org.jspecify.annotations.Nullable;

import java.util.List;

@Schema(
        name = "EventSummary",
        description =
                "An event, without its place, family and description. Its participants are among"
                        + " the related people.")
public record EventSummaryResponse(
        String id,
        @KeysOf(EventType.class) String type,
        @Nullable String customType,
        @Nullable DateBody date,
        List<ParticipantBody> participants,
        @Schema(description = RelatedResponse.DELETED_DESCRIPTION) boolean deleted) {

    static EventSummaryResponse from(final EventSummary event) {
        return new EventSummaryResponse(
                event.id().toString(),
                event.type().key(),
                event.customType(),
                DateBody.from(event.date()),
                event.participants().stream().map(ParticipantBody::from).toList(),
                event.deleted());
    }
}
