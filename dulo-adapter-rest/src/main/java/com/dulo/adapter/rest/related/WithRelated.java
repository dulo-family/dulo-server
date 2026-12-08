package com.dulo.adapter.rest.related;

import com.dulo.core.related.port.in.Related;
import com.dulo.core.related.port.in.RelatedRecords;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.function.Function;

/**
 * A record and the summaries of the records it links to, as one object: the record's members and
 * {@code related}.
 *
 * @param <T> the record's response type
 */
public record WithRelated<T>(
        @JsonUnwrapped T record,
        @Schema(description = "Summaries of the records this one links to.")
                RelatedResponse related) {

    public static <T> WithRelated<T> of(final T record, final RelatedRecords related) {
        return new WithRelated<>(record, RelatedResponse.from(related));
    }

    /** The record, mapped to its response, with its summaries. */
    public static <D, T> WithRelated<T> from(
            final Related<D> record, final Function<? super D, ? extends T> mapper) {
        return new WithRelated<>(
                mapper.apply(record.value()), RelatedResponse.from(record.related()));
    }
}
