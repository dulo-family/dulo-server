package com.dulo.adapter.rest.audit;

import com.dulo.adapter.rest.related.HistoryRelatedResponse;
import com.dulo.core.audit.port.in.HistoryPage;

import io.swagger.v3.oas.annotations.media.Schema;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * One page of changes, with the names of who made them and of what they are about. Read the next
 * page by passing {@code next} as the {@code after} parameter.
 */
@Schema(name = "HistoryPage")
public record HistoryPageResponse(
        List<ChangeEventResponse> items,
        @Schema(
                        description =
                                "Opaque cursor of the next page: pass it as `after`. Null on the"
                                        + " last page.")
                @Nullable String next,
        @Schema(description = "The names of the users and records the changes refer to.")
                HistoryRelatedResponse related,
        @Schema(description = "How many changes match the filters, on all pages.") long total) {

    public static HistoryPageResponse from(final HistoryPage page) {
        return new HistoryPageResponse(
                page.changes().items().stream().map(ChangeEventResponse::from).toList(),
                page.changes().next(),
                HistoryRelatedResponse.from(page),
                page.changes().total());
    }
}
