package com.dulo.core.related.service;

import com.dulo.core.access.service.Grant;
import com.dulo.core.related.port.in.RecordIds;
import com.dulo.core.related.port.in.Related;
import com.dulo.core.related.port.in.RelatedRecords;
import com.dulo.core.related.port.out.RelatedRecordsRepository;
import com.dulo.domain.feature.Feature;
import com.dulo.domain.shared.CursorPage;

import java.util.Set;
import java.util.function.Function;

/**
 * Summarizes the records a use case's result links to. Call it inside the use case's unit of work,
 * so the result and its summaries are one snapshot.
 */
public class RelatedRecordsReader {

    private final RelatedRecordsRepository repository;

    public RelatedRecordsReader(final RelatedRecordsRepository repository) {
        this.repository = repository;
    }

    private static <T> Set<T> ifViewable(
            final Set<Feature> viewable, final Feature feature, final Set<T> ids) {
        return viewable.contains(feature) ? ids : Set.of();
    }

    /**
     * Summaries of the records, of the people the families and events name, and of the places
     * around the places. Types of records the caller may not view are left out: without families or
     * events, so are the people they name, and without events, the people's birth and death dates.
     *
     * @param grant the caller's access check
     */
    public RelatedRecords summarize(final Grant grant, final RecordIds ids) {
        final Set<Feature> viewable = grant.viewable();
        final RecordIds allowed =
                new RecordIds(
                        ifViewable(viewable, Feature.PEOPLE, ids.people()),
                        ifViewable(viewable, Feature.FAMILIES, ids.families()),
                        ifViewable(viewable, Feature.PLACES, ids.places()),
                        ifViewable(viewable, Feature.EVENTS, ids.events()));
        if (allowed.isEmpty()) {
            return RelatedRecords.none();
        }
        return this.repository.find(
                allowed, viewable.contains(Feature.PEOPLE), viewable.contains(Feature.EVENTS));
    }

    /** The value with the summaries of the records, as {@link #summarize} reads them. */
    public <T> Related<T> with(final Grant grant, final T value, final RecordIds ids) {
        return new Related<>(value, this.summarize(grant, ids));
    }

    /**
     * The page with the summaries of the records its items link to, as {@link #summarize} reads
     * them.
     */
    public <T> Related<CursorPage<T>> withPage(
            final Grant grant,
            final CursorPage<T> page,
            final Function<? super T, RecordIds> linkedFrom) {
        return this.with(
                grant, page, RecordIds.union(page.items().stream().map(linkedFrom).toList()));
    }
}
