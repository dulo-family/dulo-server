package com.dulo.core.person.port.in;

import com.dulo.core.audit.port.in.HistoryFilter;
import com.dulo.core.audit.port.in.HistoryPage;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.audit.ChangeEventId;
import com.dulo.domain.audit.ChangeSort;
import com.dulo.domain.person.Person;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.person.PersonName;
import com.dulo.domain.person.PersonSort;
import com.dulo.domain.person.Sex;
import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.user.UserId;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Lists, reads and changes people. Needs the {@code people} feature, with the access each method
 * names.
 */
public interface ManagePeopleUseCase {

    /**
     * One page of people, sorted by their primary name. Needs view access.
     *
     * @param search words that the person's names must all contain, ignoring case and accents, and
     *     matching across Cyrillic and Latin letters; each word may be in any of the names. Null
     *     for all.
     * @throws IllegalArgumentException for a search longer than {@link
     *     com.dulo.domain.shared.SearchText#MAX_SEARCH_LENGTH}
     * @throws com.dulo.domain.access.AccessDeniedException if the caller may not view people
     */
    CursorPage<Person> people(UserId caller, @Nullable String search, PageRequest<PersonSort> page);

    /**
     * Needs view access.
     *
     * @throws com.dulo.domain.shared.NotFoundException if the person doesn't exist
     */
    Person person(UserId caller, PersonId id);

    /** Needs create access. */
    Person createPerson(UserId caller, PersonContent content);

    /**
     * Replaces everything about the person. Needs edit access.
     *
     * @param expectedVersion the version the caller saw
     * @throws com.dulo.domain.shared.NotFoundException if the person doesn't exist
     * @throws com.dulo.domain.shared.ConcurrentModificationException if the version is stale
     */
    Person replacePerson(UserId caller, PersonId id, long expectedVersion, PersonContent content);

    /**
     * Deletes the person. Needs delete access.
     *
     * @param confirmed whether to delete them even if other records refer to them, removing those
     *     references
     * @throws com.dulo.domain.shared.NotFoundException if the person doesn't exist
     * @throws com.dulo.domain.shared.ConcurrentModificationException if the version is stale
     * @throws com.dulo.core.shared.port.in.HasLinksException if other records refer to them and the
     *     deletion is not confirmed
     */
    void deletePerson(UserId caller, PersonId id, long expectedVersion, boolean confirmed);

    /**
     * Brings the person back to their state right after one of their changes, as a new change. A
     * deleted person comes back with the links their deletion removed, where the other records
     * still exist and take them. Needs edit access, or create access for a deleted person.
     *
     * @param eventId the change whose result to restore
     * @param expectedVersion the version the caller saw; required while the person exists
     * @param confirmed whether to restore even if some links can't come back, leaving them out
     * @throws com.dulo.domain.shared.NotFoundException if the person never existed, or the change
     *     isn't one of their
     * @throws IllegalArgumentException if the change is a deletion
     * @throws com.dulo.core.shared.port.in.VersionRequiredException if the person exists and no
     *     version is given
     * @throws com.dulo.domain.shared.ConcurrentModificationException if the version is stale
     * @throws com.dulo.core.shared.port.in.RestoreConflictException if some links can't come back
     *     and the restore is not confirmed
     */
    Person restorePerson(
            UserId caller,
            PersonId id,
            ChangeEventId eventId,
            @Nullable Long expectedVersion,
            boolean confirmed);

    /**
     * One page of the changes to the person, also after they were deleted. Needs view access. With
     * the names of the users who made them and of the records they name.
     *
     * @throws com.dulo.domain.shared.NotFoundException if the person never existed
     */
    HistoryPage personHistory(
            UserId caller, PersonId id, HistoryFilter filter, PageRequest<ChangeSort> page);

    /**
     * Everything about a person that users set.
     *
     * @param names the primary name first
     */
    record PersonContent(List<PersonName> names, Sex sex, @Nullable String notes) {

        public PersonContent {
            names = List.copyOf(names);
        }
    }
}
