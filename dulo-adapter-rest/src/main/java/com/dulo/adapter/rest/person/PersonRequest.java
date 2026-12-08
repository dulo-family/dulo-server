package com.dulo.adapter.rest.person;

import com.dulo.adapter.rest.genealogy.PersonNameBody;
import com.dulo.adapter.rest.openapi.KeysOf;
import com.dulo.adapter.rest.request.RequestBodies;
import com.dulo.core.person.port.in.ManagePeopleUseCase.PersonContent;
import com.dulo.domain.person.Sex;

import io.swagger.v3.oas.annotations.media.Schema;

import org.jspecify.annotations.Nullable;

import java.util.List;

/** Everything about a person; a change replaces all of it. */
record PersonRequest(
        @Schema(description = "The person's names, the primary one first; may be empty.")
                List<PersonNameBody> names,
        @KeysOf(Sex.class) String sex,
        @Nullable String notes) {

    /**
     * @throws IllegalArgumentException for missing or invalid values
     */
    PersonContent toContent() {
        RequestBodies.requirePresent("'names' and 'sex' are required", this.names, this.sex);
        return new PersonContent(
                this.names.stream().map(PersonNameBody::toName).toList(),
                Sex.fromKey(this.sex)
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Unknown sex '%s'".formatted(this.sex))),
                this.notes);
    }
}
