package com.dulo.core.family.port.out;

import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.family.Family;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.family.FamilySort;
import com.dulo.domain.person.PersonId;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/** Stores the families of the tree. */
public interface FamilyRepository {

    Optional<Family> find(FamilyId id);

    /**
     * A page of families, read as {@link PageRequest#readLimit()} items, and how many match on all
     * pages.
     *
     * @param terms folded words that must each be in the {@link
     *     com.dulo.domain.person.PersonName#searchText()} of a name of one of the family's
     *     partners, not necessarily the same one; none for all
     * @param member only families with this person as a partner or child, or null for all
     */
    PageRequest.Found<Family> find(
            List<String> terms, @Nullable PersonId member, PageRequest<FamilySort> page);

    /** All families with the person as a partner or child, sorted by id. */
    List<Family> findWithMember(PersonId member);

    /**
     * Inserts a new family or updates an existing one.
     *
     * @return the stored family with its new version
     * @throws com.dulo.domain.shared.ConcurrentModificationException if {@code family.version()} is
     *     stale
     */
    Family save(Family family);

    /**
     * @throws com.dulo.domain.shared.ConcurrentModificationException if {@code family.version()} is
     *     stale
     */
    void delete(Family family);
}
