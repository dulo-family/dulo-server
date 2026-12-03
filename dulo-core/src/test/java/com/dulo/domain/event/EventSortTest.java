package com.dulo.domain.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.dulo.domain.date.GenealogicalDate;
import com.dulo.domain.date.PartialDate;
import com.dulo.domain.shared.PagePosition;
import com.dulo.domain.shared.SortOrder;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;

class EventSortTest {

    private static Event event(final @Nullable GenealogicalDate date) {
        return Event.create(EventType.BIRTH, null, date, null, null, null, List.of());
    }

    @Test
    void undatedEventsHoldTheKeyThatSortsThemLast() {
        final Event dated = event(GenealogicalDate.exact(PartialDate.ofYear(1890)));
        final Event undated = event(null);

        assertThat(EventSort.DATE.position(dated, SortOrder.ASC).sortKey())
                .isEqualTo(dated.sortKey());
        assertThat(EventSort.DATE.position(dated, SortOrder.DESC).sortKey())
                .isEqualTo(dated.sortKey());
        assertThat(EventSort.DATE.position(undated, SortOrder.ASC).sortKey())
                .isEqualTo(Event.UNDATED_SORT_KEY);
        assertThat(EventSort.DATE.position(undated, SortOrder.DESC).sortKey())
                .isEqualTo(EventSort.UNDATED_DESCENDING_SORT_KEY)
                .isLessThan(dated.sortKey());
    }

    @Test
    void createdSortsByTheId() {
        final Event event = event(null);

        assertThat(EventSort.CREATED.position(event, SortOrder.DESC))
                .extracting(PagePosition::sortKey, PagePosition::id)
                .containsExactly(event.id().toString(), event.id().value());
    }
}
