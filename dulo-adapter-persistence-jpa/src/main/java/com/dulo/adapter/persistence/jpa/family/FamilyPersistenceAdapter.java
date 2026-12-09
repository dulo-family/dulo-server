package com.dulo.adapter.persistence.jpa.family;

import com.dulo.adapter.persistence.jpa.shared.Keyset;
import com.dulo.core.family.port.out.FamilyRepository;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.family.Child;
import com.dulo.domain.family.ChildRelation;
import com.dulo.domain.family.Family;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.family.FamilySort;
import com.dulo.domain.family.RelationshipType;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.shared.ConcurrentModificationException;
import com.dulo.domain.shared.SortOrder;

import jakarta.persistence.EntityManager;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

class FamilyPersistenceAdapter implements FamilyRepository {

    private final FamilyJpaRepository repository;
    private final EntityManager entityManager;

    FamilyPersistenceAdapter(
            final FamilyJpaRepository repository, final EntityManager entityManager) {
        this.repository = repository;
        this.entityManager = entityManager;
    }

    private static void checkVersion(final Family family, final long actual) {
        if (family.version() != actual) {
            throw new ConcurrentModificationException(
                    "Family", family.id(), family.version(), actual);
        }
    }

    private static Child toDomain(final FamilyChildRow row) {
        return new Child(
                PersonId.parse(row.personId()),
                ChildRelation.fromKey(row.relation())
                        .orElseThrow(() ->
                                new IllegalStateException(
                                        "Unknown child relation '%s'".formatted(row.relation()))));
    }

    /** The families with the person as a partner or child; all for null. */
    private static Keyset withMember(final @Nullable PersonId member) {
        final Keyset keyset = new Keyset();
        if (member != null) {
            keyset.where(
                    "(exists (select 1 from FamilyJpaEntity withPartner join withPartner.partners"
                            + " partner where withPartner = f and partner = :member)"
                            + " or exists (select 1 from FamilyJpaEntity withChild join"
                            + " withChild.children child where withChild = f and child.personId"
                            + " = :member))",
                    Map.of("member", member.toString()));
        }
        return keyset;
    }

    private static Family toDomain(final FamilyJpaEntity entity) {
        return new Family(
                FamilyId.parse(entity.getId()),
                entity.getPartners().stream().map(PersonId::parse).toList(),
                RelationshipType.fromKey(entity.getRelationshipType())
                        .orElseThrow(() ->
                                new IllegalStateException(
                                        "Unknown relationship type '%s'"
                                                .formatted(entity.getRelationshipType()))),
                entity.getChildren().stream().map(FamilyPersistenceAdapter::toDomain).toList(),
                entity.getVersion());
    }

    @Override
    public Optional<Family> find(final FamilyId id) {
        return this.repository.findById(id.toString()).map(FamilyPersistenceAdapter::toDomain);
    }

    @Override
    public PageRequest.Found<Family> find(
            final List<String> terms,
            final @Nullable PersonId member,
            final PageRequest<FamilySort> page) {
        final Keyset keyset = withMember(member);
        // Each word in a name of a partner, not necessarily the same one.
        for (int i = 0; i < terms.size(); i++) {
            keyset.where(
                    ("exists (select 1 from FamilyJpaEntity withPartner join withPartner.partners"
                                    + " partner, PersonJpaEntity person join person.names n where"
                                    + " withPartner = f and person.id = partner and n.searchText"
                                    + " like :term%d%s)")
                            .formatted(i, Keyset.escape()),
                    Map.of("term" + i, Keyset.containing(terms.get(i))));
        }
        // The only sort is by id, so the id is also the sort key.
        return new PageRequest.Found<>(
                this.list(keyset.page(page, "f.id", key -> key, "f.id")),
                keyset.count(this.entityManager, "select count(f) from FamilyJpaEntity f"));
    }

    @Override
    public List<Family> findWithMember(final PersonId member) {
        return this.list(withMember(member).sorted("f.id", "f.id", SortOrder.ASC));
    }

    @Override
    public Family save(final Family family) {
        final String id = family.id().toString();
        final FamilyJpaEntity entity =
                this.repository
                        .findById(id)
                        .map(existing -> {
                            checkVersion(family, existing.getVersion());
                            return existing;
                        })
                        .orElseGet(() -> {
                            checkVersion(family, 0L);
                            return new FamilyJpaEntity(id);
                        });
        entity.setRelationshipType(family.relationshipType().key());
        entity.setPartners(family.partners().stream().map(PersonId::toString).toList());
        entity.setChildren(
                family.children().stream()
                        .map(child ->
                                new FamilyChildRow(
                                        child.person().toString(), child.relation().key()))
                        .toList());
        return toDomain(this.repository.saveAndFlush(entity));
    }

    @Override
    public void delete(final Family family) {
        final FamilyJpaEntity entity =
                this.repository
                        .findById(family.id().toString())
                        .orElseThrow(() ->
                                new ConcurrentModificationException(
                                        "Family", family.id(), family.version(), -1));
        checkVersion(family, entity.getVersion());
        this.repository.delete(entity);
        this.repository.flush();
    }

    private List<Family> list(final Keyset keyset) {
        return keyset
                .list(this.entityManager, "select f from FamilyJpaEntity f", FamilyJpaEntity.class)
                .stream()
                .map(FamilyPersistenceAdapter::toDomain)
                .toList();
    }
}
