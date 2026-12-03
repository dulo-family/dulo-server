package com.dulo.domain.person;

import com.dulo.domain.shared.SearchText;
import com.dulo.domain.shared.Texts;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * A person of the family tree.
 *
 * @param names the person's names, the primary one first; none for a person whose name is unknown
 * @param notes free text about the person
 * @param version optimistic-locking version, 0 for a person that has not been stored yet
 */
public record Person(
        PersonId id, List<PersonName> names, Sex sex, @Nullable String notes, long version) {

    public static final int MAX_NAMES = 20;
    public static final int NOTES_MAX_LENGTH = 10_000;

    public Person {
        Objects.requireNonNull(id, "id");
        names = List.copyOf(names);
        if (names.size() > MAX_NAMES) {
            throw new IllegalArgumentException(
                    "A person has at most %d names".formatted(MAX_NAMES));
        }
        Objects.requireNonNull(sex, "sex");
        notes = Texts.optional(notes, NOTES_MAX_LENGTH, "The notes");
        if (version < 0) {
            throw new IllegalArgumentException("version must not be negative");
        }
    }

    /** A new person, not stored yet. */
    public static Person create(
            final List<PersonName> names, final Sex sex, final @Nullable String notes) {
        return new Person(PersonId.newId(), names, sex, notes, 0);
    }

    /**
     * The text people are sorted by: the primary name as "given, surname" or "surname, given", made
     * {@link SearchText#sortable sortable}. People without a name sort first, then those without
     * the first part.
     *
     * @param primary the person's first name, or null for a person without names
     */
    public static String sortName(final PersonSort sort, final @Nullable PersonName primary) {
        if (primary == null) {
            return "";
        }
        final String given = Objects.requireNonNullElse(primary.given(), "");
        final String surname = Objects.requireNonNullElse(primary.surname(), "");
        return SearchText.sortable(
                sort == PersonSort.GIVEN ? given + ", " + surname : surname + ", " + given);
    }

    /** See {@link #sortName(PersonSort, PersonName)}. */
    public String sortName(final PersonSort sort) {
        return sortName(sort, names.isEmpty() ? null : names.getFirst());
    }
}
