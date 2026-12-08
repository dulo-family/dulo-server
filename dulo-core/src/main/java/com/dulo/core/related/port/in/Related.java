package com.dulo.core.related.port.in;

import java.util.Objects;

/**
 * A result and the summaries of the records it links to, read in the same unit of work.
 *
 * @param value a record, or a page of records
 * @param related summaries of the records it links to, of the types the caller may view
 * @param <T> the type of the result
 */
public record Related<T>(T value, RelatedRecords related) {

    public Related {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(related, "related");
    }
}
