package com.dulo.adapter.rest.related;

import com.dulo.core.audit.port.in.HistoryPage;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;

/** The names of who made a page of changes and of what the changes are about, by type and id. */
@Schema(
        name = "HistoryRelated",
        description =
                "Short summaries of what the changes are about, by type and id: the changed"
                        + " records, the records named in their values and removed links, and,"
                        + " as for the records' own responses, the people of the families and"
                        + " events and the places around the places. Deleted records are shown"
                        + " as they were last. A type the caller can't view, or whose feature is"
                        + " off, is left out: show its ids as hidden records. The users are"
                        + " named for everyone who may read the changes.")
public record HistoryRelatedResponse(
        Map<String, PersonSummaryResponse> people,
        Map<String, FamilySummaryResponse> families,
        Map<String, PlaceSummaryResponse> places,
        Map<String, EventSummaryResponse> events,
        @Schema(
                        description =
                                "The users who made the changes, and the users the changes are"
                                        + " about.")
                Map<String, UserSummaryResponse> users,
        @Schema(description = "The tree, if changes are about its settings.")
                Map<String, TreeSummaryResponse> trees) {

    public static HistoryRelatedResponse from(final HistoryPage page) {
        final RelatedResponse records = RelatedResponse.from(page.related());
        return new HistoryRelatedResponse(
                records.people(),
                records.families(),
                records.places(),
                records.events(),
                RelatedResponse.byId(page.users(), UserSummaryResponse::from),
                RelatedResponse.byId(page.trees(), TreeSummaryResponse::from));
    }
}
