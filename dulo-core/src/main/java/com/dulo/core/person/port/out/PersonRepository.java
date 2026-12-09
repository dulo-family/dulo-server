package com.dulo.core.person.port.out;

import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.person.Person;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.person.PersonSort;

import java.util.List;
import java.util.Optional;

/** Stores the people of the tree. */
public interface PersonRepository {

    Optional<Person> find(PersonId id);

    /**
     * People sorted by {@link Person#sortName(PersonSort)}, then by id, in the page's order, read
     * with its {@link PageRequest#readLimit()}, and how many match on all pages.
     *
     * @param terms folded words that must each be in the {@link
     *     com.dulo.domain.person.PersonName#searchText()} of one of the person's names; none for
     *     all
     */
    PageRequest.Found<Person> find(List<String> terms, PageRequest<PersonSort> page);

    /**
     * Inserts a new person or updates an existing one.
     *
     * @return the stored person with its new version
     * @throws com.dulo.domain.shared.ConcurrentModificationException if {@code person.version()} is
     *     stale
     */
    Person save(Person person);

    /**
     * @throws com.dulo.domain.shared.ConcurrentModificationException if {@code person.version()} is
     *     stale
     */
    void delete(Person person);
}
