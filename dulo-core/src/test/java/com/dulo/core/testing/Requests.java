package com.dulo.core.testing;

import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.audit.ChangeSort;
import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.shared.SortOrder;

/** Page requests that tests share. */
public final class Requests {

    /** A record's whole history in one page, oldest first, as tests read it. */
    public static final PageRequest<ChangeSort> WHOLE_HISTORY =
            new PageRequest<>(ChangeSort.TIME, SortOrder.ASC, null, CursorPage.MAX_LIMIT);

    private Requests() {}
}
