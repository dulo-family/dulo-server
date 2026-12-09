package com.dulo.adapter.persistence.jpa.audit;

import com.dulo.adapter.persistence.jpa.shared.Keyset;
import com.dulo.core.audit.port.out.ChangeEventRepository;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.audit.ChangeEvent;
import com.dulo.domain.audit.ChangeEventId;
import com.dulo.domain.audit.ChangeEventQuery;
import com.dulo.domain.audit.ChangeKind;
import com.dulo.domain.audit.ChangeSort;
import com.dulo.domain.audit.EntityType;
import com.dulo.domain.user.UserId;

import jakarta.persistence.EntityManager;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

class ChangeEventPersistenceAdapter implements ChangeEventRepository {

    private final ChangeEventJpaRepository repository;
    private final EntityManager entityManager;

    ChangeEventPersistenceAdapter(
            final ChangeEventJpaRepository repository, final EntityManager entityManager) {
        this.repository = repository;
        this.entityManager = entityManager;
    }

    private static ChangeEventJpaEntity toEntity(final ChangeEvent event) {
        return new ChangeEventJpaEntity(
                event.id().toString(),
                event.at(),
                event.actor().toString(),
                event.entityType().key(),
                event.entityId(),
                event.entityVersion(),
                event.kind().key(),
                event.correlationId().toString(),
                ChangeEventJson.FORMAT_VERSION,
                ChangeEventJson.changes(event.changes()),
                ChangeEventJson.links(event.removedLinks()));
    }

    private static ChangeEvent toDomain(final ChangeEventJpaEntity entity) {
        return new ChangeEvent(
                ChangeEventId.parse(entity.getEventId()),
                entity.getSequence(),
                entity.getOccurredAt(),
                UserId.parse(entity.getActorId()),
                ChangeEventJson.entityType(entity.getEntityType()),
                entity.getEntityId(),
                entity.getEntityVersion(),
                ChangeKind.valueOf(entity.getKind().toUpperCase(Locale.ROOT)),
                UUID.fromString(entity.getCorrelationId()),
                ChangeEventJson.changes(entity.getFormatVersion(), entity.getChanges()),
                ChangeEventJson.links(entity.getFormatVersion(), entity.getRemovedLinks()));
    }

    @Override
    public ChangeEvent append(final ChangeEvent event) {
        if (event.sequence() != 0) {
            throw new IllegalArgumentException("The event is already stored");
        }
        return event.withSequence(this.repository.saveAndFlush(toEntity(event)).getSequence());
    }

    @Override
    public List<ChangeEvent> history(final EntityType entityType, final String entityId) {
        return this.repository
                .findAllByEntityTypeAndEntityIdOrderBySequenceAsc(entityType.key(), entityId)
                .stream()
                .map(ChangeEventPersistenceAdapter::toDomain)
                .toList();
    }

    @Override
    public Map<String, List<ChangeEvent>> histories(
            final EntityType entityType, final Collection<String> entityIds) {
        final Map<String, List<ChangeEvent>> histories = new LinkedHashMap<>();
        if (entityIds.isEmpty()) {
            return histories;
        }
        this.repository
                .findAllByEntityTypeAndEntityIdInOrderBySequenceAsc(entityType.key(), entityIds)
                .forEach(entity ->
                        histories
                                .computeIfAbsent(entity.getEntityId(), _ -> new ArrayList<>())
                                .add(toDomain(entity)));
        return histories;
    }

    @Override
    public boolean exists(final EntityType entityType, final String entityId) {
        return this.repository.existsByEntityTypeAndEntityId(entityType.key(), entityId);
    }

    /** Builds the query from the filters that are set, so every database gets plain conditions. */
    @Override
    public PageRequest.Found<ChangeEvent> find(
            final ChangeEventQuery query, final PageRequest<ChangeSort> page) {
        final Keyset keyset =
                new Keyset()
                        .where(
                                "e.entityType in :types",
                                Map.of(
                                        "types",
                                        query.entityTypes().stream()
                                                .map(EntityType::key)
                                                .toList()));
        final String entityId = query.entityId();
        if (entityId != null) {
            keyset.where("e.entityId = :entityId", Map.of("entityId", entityId));
        }
        final UserId actor = query.actor();
        if (actor != null) {
            keyset.where("e.actorId = :actorId", Map.of("actorId", actor.toString()));
        }
        final Instant from = query.from();
        if (from != null) {
            keyset.where("e.occurredAt >= :from", Map.of("from", from));
        }
        final Instant to = query.to();
        if (to != null) {
            keyset.where("e.occurredAt < :to", Map.of("to", to));
        }
        // Sequences are unique, so the id never decides.
        return new PageRequest.Found<>(
                keyset
                        .page(page, "e.sequence", Long::valueOf, "e.eventId")
                        .list(
                                this.entityManager,
                                "select e from ChangeEventJpaEntity e",
                                ChangeEventJpaEntity.class)
                        .stream()
                        .map(ChangeEventPersistenceAdapter::toDomain)
                        .toList(),
                keyset.count(this.entityManager, "select count(e) from ChangeEventJpaEntity e"));
    }
}
