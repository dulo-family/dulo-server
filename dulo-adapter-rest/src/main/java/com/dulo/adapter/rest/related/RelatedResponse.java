package com.dulo.adapter.rest.related;

import com.dulo.core.related.port.in.RelatedRecords;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/** Summaries of the records a response links to, by type and id. */
@Schema(
        name = "Related",
        description =
                "Short summaries of the records the response links to, by type and id: people,"
                        + " with the partners of the families and the participants of the"
                        + " events, and places, with every place they lie in. A type the caller"
                        + " can't view, or whose feature is off, is left out, and so is a record"
                        + " that no longer exists: show its links as hidden records.")
public record RelatedResponse(
        Map<String, PersonSummaryResponse> people,
        Map<String, FamilySummaryResponse> families,
        Map<String, PlaceSummaryResponse> places,
        @Schema(description = "Only problems link to events, so records leave this empty.")
                Map<String, EventSummaryResponse> events) {

    /** The OpenAPI description of the summaries' {@code deleted} member. */
    static final String DELETED_DESCRIPTION =
            "Whether the record is deleted. Only change histories name deleted records, and show"
                    + " them as they were last.";

    public static RelatedResponse from(final RelatedRecords related) {
        return new RelatedResponse(
                byId(related.people(), PersonSummaryResponse::from),
                byId(related.families(), FamilySummaryResponse::from),
                byId(related.places(), PlaceSummaryResponse::from),
                byId(related.events(), EventSummaryResponse::from));
    }

    /** The summaries by id, sorted, so responses don't change from one call to the next. */
    static <K, S, R> Map<String, R> byId(final Map<K, S> summaries, final Function<S, R> mapper) {
        final Map<String, R> byId = new TreeMap<>();
        summaries.forEach((id, summary) -> byId.put(id.toString(), mapper.apply(summary)));
        return byId;
    }
}
