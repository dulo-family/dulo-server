package com.dulo.core.related.port.in;

import com.dulo.domain.family.Family;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.family.RelationshipType;
import com.dulo.domain.person.PersonId;

import java.util.List;
import java.util.Objects;

/**
 * A family, without the children.
 *
 * @param deleted whether the family is deleted: the summary then shows its last state
 */
public record FamilySummary(
        FamilyId id, List<PersonId> partners, RelationshipType relationshipType, boolean deleted) {

    public FamilySummary {
        Objects.requireNonNull(id, "id");
        partners = List.copyOf(partners);
        Objects.requireNonNull(relationshipType, "relationshipType");
    }

    public static FamilySummary of(final Family family) {
        return new FamilySummary(family.id(), family.partners(), family.relationshipType(), false);
    }

    /** A deleted family, in its last state. */
    public static FamilySummary deleted(final Family family) {
        return new FamilySummary(family.id(), family.partners(), family.relationshipType(), true);
    }
}
