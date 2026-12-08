package com.dulo.core.related.port.out;

import com.dulo.core.related.port.in.RecordIds;
import com.dulo.core.related.port.in.RelatedRecords;

/**
 * Reads summaries of records. The store derives the records around the ones asked for, so the
 * caller never feeds the result of one read into the next.
 */
public interface RelatedRecordsRepository {

    /**
     * Summaries of the events, the families, the places with every place around them up to the
     * outermost one, and of the people together with the participants of the events and the
     * partners of the families. Records that don't exist are left out.
     *
     * @param withPeople whether to summarize people at all
     * @param withLifeDates whether people's summaries have the dates of their births and deaths
     */
    RelatedRecords find(RecordIds ids, boolean withPeople, boolean withLifeDates);
}
