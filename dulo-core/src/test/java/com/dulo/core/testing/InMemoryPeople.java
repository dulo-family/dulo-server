package com.dulo.core.testing;

import com.dulo.core.person.port.out.PersonRepository;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.person.Person;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.person.PersonName;
import com.dulo.domain.person.PersonSort;
import com.dulo.domain.shared.ConcurrentModificationException;
import com.dulo.domain.shared.PagePosition;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Keeps people in a map, sorted, searched and versioned like the real adapter. */
public final class InMemoryPeople implements PersonRepository {

    private final Map<PersonId, Person> people = new LinkedHashMap<>();

    @Override
    public Optional<Person> find(final PersonId id) {
        return Optional.ofNullable(this.people.get(id));
    }

    @Override
    public PageRequest.Found<Person> find(
            final List<String> terms, final PageRequest<PersonSort> page) {
        final PersonSort sort = page.sort();
        return Pages.read(
                this.people.values().stream()
                        .filter(p ->
                                terms.stream()
                                        .allMatch(term ->
                                                p.names().stream()
                                                        .map(PersonName::searchText)
                                                        .anyMatch(text -> text.contains(term))))
                        .toList(),
                p -> new PagePosition(p.sortName(sort), p.id().value()),
                Comparator.naturalOrder(),
                page);
    }

    @Override
    public Person save(final Person person) {
        final long actual =
                Optional.ofNullable(this.people.get(person.id())).map(Person::version).orElse(0L);
        if (person.version() != actual) {
            throw new ConcurrentModificationException(
                    "Person", person.id(), person.version(), actual);
        }
        final boolean isNew = !this.people.containsKey(person.id());
        final Person stored =
                new Person(
                        person.id(),
                        person.names(),
                        person.sex(),
                        person.notes(),
                        isNew ? 0 : person.version() + 1);
        this.people.put(stored.id(), stored);
        return stored;
    }

    @Override
    public void delete(final Person person) {
        final Person stored = this.people.get(person.id());
        if (stored == null || stored.version() != person.version()) {
            throw new ConcurrentModificationException(
                    "Person",
                    person.id(),
                    person.version(),
                    stored == null ? -1 : stored.version());
        }
        this.people.remove(person.id());
    }
}
