package com.dulo.core.related.port.in;

import com.dulo.domain.date.GenealogicalDate;
import com.dulo.domain.person.Person;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.person.PersonName;
import com.dulo.domain.person.Sex;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * A person, without the notes.
 *
 * @param names the person's names, the primary one first
 * @param birth the date of the person's birth: of the earliest dated birth event in which they are
 *     a principal participant; null without one
 * @param death the date of the person's death, found like the birth
 */
public record PersonSummary(
        PersonId id,
        List<PersonName> names,
        Sex sex,
        @Nullable GenealogicalDate birth,
        @Nullable GenealogicalDate death) {

    public PersonSummary {
        Objects.requireNonNull(id, "id");
        names = List.copyOf(names);
        Objects.requireNonNull(sex, "sex");
    }

    public static PersonSummary of(
            final Person person,
            final @Nullable GenealogicalDate birth,
            final @Nullable GenealogicalDate death) {
        return new PersonSummary(person.id(), person.names(), person.sex(), birth, death);
    }
}
