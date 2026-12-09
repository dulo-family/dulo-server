package com.dulo.core.audit.port.out;

import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.audit.ChangeEvent;
import com.dulo.domain.audit.ChangeEventQuery;
import com.dulo.domain.audit.ChangeSort;
import com.dulo.domain.audit.EntityType;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Stores the audit history. Events are only ever appended, never changed or removed. */
public interface ChangeEventRepository {

    /**
     * Appends an event to the audit history.
     *
     * @return the stored event, with its {@link ChangeEvent#sequence()}
     */
    ChangeEvent append(ChangeEvent event);

    /** All events of one record, oldest first: what replaying the record needs. */
    List<ChangeEvent> history(EntityType entityType, String entityId);

    /**
     * The events of each of the records of one type, oldest first, read together.
     *
     * @return the histories by record id; records without events are left out
     */
    Map<String, List<ChangeEvent>> histories(EntityType entityType, Collection<String> entityIds);

    /** Whether the record has any event, i.e. ever existed. */
    boolean exists(EntityType entityType, String entityId);

    /**
     * Matching events, in the page's order, read with its {@link PageRequest#readLimit()}, and how
     * many match on all pages.
     */
    PageRequest.Found<ChangeEvent> find(ChangeEventQuery query, PageRequest<ChangeSort> page);
}
