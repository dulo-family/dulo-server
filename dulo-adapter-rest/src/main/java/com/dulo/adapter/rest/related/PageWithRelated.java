package com.dulo.adapter.rest.related;

import com.dulo.core.related.port.in.Related;
import com.dulo.core.related.port.in.RelatedRecords;
import com.dulo.domain.shared.CursorPage;

import io.swagger.v3.oas.annotations.media.Schema;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Function;

/**
 * One page of a list of records, with the summaries of the records they link to. Read the next page
 * by passing {@code next} as the {@code after} parameter.
 */
public record PageWithRelated<T>(
        List<T> items,
        @Schema(
                        description =
                                "Opaque cursor of the next page: pass it as `after`. Null on the"
                                        + " last page.")
                @Nullable String next,
        @Schema(description = "Summaries of the records the items link to, for all of them.")
                RelatedResponse related,
        @Schema(description = "How many items match the filters, on all pages.") long total) {

    public static <D, T> PageWithRelated<T> from(
            final CursorPage<D> page,
            final Function<? super D, ? extends T> mapper,
            final RelatedRecords related) {
        return new PageWithRelated<>(
                page.items().stream().<T>map(mapper).toList(),
                page.next(),
                RelatedResponse.from(related),
                page.total());
    }

    /** The page, its items mapped to their responses, with the summaries. */
    public static <D, T> PageWithRelated<T> from(
            final Related<CursorPage<D>> page, final Function<? super D, ? extends T> mapper) {
        return from(page.value(), mapper, page.related());
    }
}
