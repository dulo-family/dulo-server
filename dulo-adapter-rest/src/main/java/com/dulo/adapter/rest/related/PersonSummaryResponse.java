package com.dulo.adapter.rest.related;

import com.dulo.adapter.rest.genealogy.DateBody;
import com.dulo.adapter.rest.genealogy.PersonNameBody;
import com.dulo.adapter.rest.openapi.KeysOf;
import com.dulo.core.related.port.in.PersonSummary;
import com.dulo.domain.person.Sex;

import io.swagger.v3.oas.annotations.media.Schema;

import org.jspecify.annotations.Nullable;

import java.util.List;

@Schema(name = "PersonSummary", description = "A person, without the notes.")
public record PersonSummaryResponse(
        String id,
        @Schema(description = "The person's names, the primary one first.")
                List<PersonNameBody> names,
        @KeysOf(Sex.class) String sex,
        @Schema(
                        description =
                                "The date of the earliest dated birth event in which the person is"
                                        + " a principal participant. Null without one, and"
                                        + " without view access to events.")
                @Nullable DateBody birth,
        @Schema(description = "The date of the person's death, found like the birth.")
                @Nullable DateBody death,
        @Schema(description = RelatedResponse.DELETED_DESCRIPTION) boolean deleted) {

    static PersonSummaryResponse from(final PersonSummary person) {
        return new PersonSummaryResponse(
                person.id().toString(),
                person.names().stream().map(PersonNameBody::from).toList(),
                person.sex().key(),
                DateBody.from(person.birth()),
                DateBody.from(person.death()),
                person.deleted());
    }
}
