package com.dulo.core.audit.service;

import com.dulo.core.audit.port.in.HistoryFilter;
import com.dulo.core.audit.port.out.ChangeEventRepository;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.audit.ChangeEvent;
import com.dulo.domain.audit.ChangeEventQuery;
import com.dulo.domain.audit.ChangeSort;
import com.dulo.domain.audit.EntityType;
import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.shared.NotFoundException;

import java.util.Set;

/** Reads the history of one record, which every record type's use cases offer. */
public final class Histories {

    private Histories() {}

    /**
     * One page of the record's changes, also after it was deleted. The caller checks access first.
     *
     * @param what the record type's name for the not-found error, such as {@code Person}
     * @throws NotFoundException if the record never existed
     */
    public static CursorPage<ChangeEvent> page(
            final ChangeEventRepository events,
            final EntityType type,
            final Object id,
            final String what,
            final HistoryFilter filter,
            final PageRequest<ChangeSort> page) {
        if (!events.exists(type, id.toString())) {
            throw new NotFoundException(what, id);
        }
        final ChangeEventQuery query =
                new ChangeEventQuery(
                        Set.of(type), id.toString(), filter.actor(), filter.from(), filter.to());
        return page.page(events.find(query, page), ChangeSort::position);
    }
}
