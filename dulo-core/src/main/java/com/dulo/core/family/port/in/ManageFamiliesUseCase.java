package com.dulo.core.family.port.in;

import com.dulo.core.audit.port.in.HistoryFilter;
import com.dulo.core.audit.port.in.HistoryPage;
import com.dulo.core.related.port.in.Related;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.audit.ChangeEventId;
import com.dulo.domain.audit.ChangeSort;
import com.dulo.domain.family.Child;
import com.dulo.domain.family.Family;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.family.FamilySort;
import com.dulo.domain.family.RelationshipType;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.user.UserId;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Lists, reads and changes families. Needs the {@code families} feature, with the access each
 * method names. Records and pages come with summaries of the records they link to, of the types the
 * caller may view, read in the same unit of work.
 */
public interface ManageFamiliesUseCase {

    /**
     * One page of families, in the order they were created, to the millisecond. Needs view access.
     *
     * @param search words that must each be in a name of one of the family's partners, not
     *     necessarily the same one, ignoring case and accents, and matching across Cyrillic and
     *     Latin letters; null for all
     * @param member only families with this person as a partner or child; null for all
     * @throws IllegalArgumentException for a search longer than {@link
     *     com.dulo.domain.shared.SearchText#MAX_SEARCH_LENGTH}
     * @throws com.dulo.domain.access.AccessDeniedException if the caller may not view families
     */
    Related<CursorPage<Family>> families(
            UserId caller,
            @Nullable String search,
            @Nullable PersonId member,
            PageRequest<FamilySort> page);

    /**
     * Needs view access.
     *
     * @throws com.dulo.domain.shared.NotFoundException if the family doesn't exist
     */
    Related<Family> family(UserId caller, FamilyId id);

    /**
     * Needs create access.
     *
     * @throws IllegalArgumentException if a partner or child doesn't exist
     */
    Related<Family> createFamily(UserId caller, FamilyContent content);

    /**
     * Replaces everything about the family. Needs edit access.
     *
     * @param expectedVersion the version the caller saw
     * @throws com.dulo.domain.shared.NotFoundException if the family doesn't exist
     * @throws com.dulo.domain.shared.ConcurrentModificationException if the version is stale
     * @throws IllegalArgumentException if a partner or child doesn't exist
     */
    Related<Family> replaceFamily(
            UserId caller, FamilyId id, long expectedVersion, FamilyContent content);

    /**
     * Deletes the family; its people stay. Needs delete access.
     *
     * @param confirmed whether to delete it even if events belong to it; they then belong to no
     *     family
     * @throws com.dulo.domain.shared.NotFoundException if the family doesn't exist
     * @throws com.dulo.domain.shared.ConcurrentModificationException if the version is stale
     * @throws com.dulo.core.shared.port.in.HasLinksException if events belong to it and the
     *     deletion is not confirmed
     */
    void deleteFamily(UserId caller, FamilyId id, long expectedVersion, boolean confirmed);

    /**
     * Brings the family back to its state right after one of its changes, as a new change. A
     * deleted family comes back with the links its deletion removed, where the other records still
     * exist and take them. Needs edit access, or create access for a deleted family.
     *
     * @param eventId the change whose result to restore
     * @param expectedVersion the version the caller saw; required while the family exists
     * @param confirmed whether to restore even if some links can't come back, leaving them out
     * @throws com.dulo.domain.shared.NotFoundException if the family never existed, or the change
     *     isn't one of its
     * @throws IllegalArgumentException if the change is a deletion
     * @throws com.dulo.core.shared.port.in.VersionRequiredException if the family exists and no
     *     version is given
     * @throws com.dulo.domain.shared.ConcurrentModificationException if the version is stale
     * @throws com.dulo.core.shared.port.in.RestoreConflictException if some links can't come back
     *     and the restore is not confirmed
     */
    Related<Family> restoreFamily(
            UserId caller,
            FamilyId id,
            ChangeEventId eventId,
            @Nullable Long expectedVersion,
            boolean confirmed);

    /**
     * One page of the changes to the family, also after it was deleted. Needs view access. With the
     * names of the users who made them and of the records they name.
     *
     * @throws com.dulo.domain.shared.NotFoundException if the family never existed
     */
    HistoryPage familyHistory(
            UserId caller, FamilyId id, HistoryFilter filter, PageRequest<ChangeSort> page);

    /** Everything about a family that users set. */
    record FamilyContent(
            List<PersonId> partners, RelationshipType relationshipType, List<Child> children) {

        public FamilyContent {
            partners = List.copyOf(partners);
            children = List.copyOf(children);
        }
    }
}
