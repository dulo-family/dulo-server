package com.dulo.core.testing;

import com.dulo.core.audit.port.out.ChangeEventRepository;
import com.dulo.core.audit.recording.ChangeRecorder;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.audit.ChangeEvent;
import com.dulo.domain.audit.ChangeEventQuery;
import com.dulo.domain.audit.ChangeKind;
import com.dulo.domain.audit.ChangeSort;
import com.dulo.domain.audit.EntityType;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Keeps the audit history in a list, filtered like the real adapter. */
public final class InMemoryChangeEvents implements ChangeEventRepository {

    private final List<ChangeEvent> events = new ArrayList<>();

    /** A recorder that appends here, at a fixed time. */
    public ChangeRecorder recorder() {
        return new ChangeRecorder(
                this, Clock.fixed(Instant.parse("2026-11-17T10:00:00Z"), ZoneOffset.UTC));
    }

    @Override
    public ChangeEvent append(final ChangeEvent event) {
        final ChangeEvent stored = event.withSequence(this.events.size() + 1L);
        this.events.add(stored);
        return stored;
    }

    @Override
    public List<ChangeEvent> history(final EntityType entityType, final String entityId) {
        return this.events.stream()
                .filter(e -> e.entityType() == entityType && e.entityId().equals(entityId))
                .toList();
    }

    @Override
    public Map<String, List<ChangeEvent>> histories(
            final EntityType entityType, final Collection<String> entityIds) {
        final Map<String, List<ChangeEvent>> histories = new LinkedHashMap<>();
        this.events.stream()
                .filter(e -> e.entityType() == entityType && entityIds.contains(e.entityId()))
                .forEach(e ->
                        histories.computeIfAbsent(e.entityId(), _ -> new ArrayList<>()).add(e));
        return histories;
    }

    @Override
    public boolean exists(final EntityType entityType, final String entityId) {
        return !this.history(entityType, entityId).isEmpty();
    }

    @Override
    public PageRequest.Found<ChangeEvent> find(
            final ChangeEventQuery query, final PageRequest<ChangeSort> page) {
        return Pages.read(
                this.events.stream()
                        .filter(e -> query.entityTypes().contains(e.entityType()))
                        .filter(e ->
                                query.entityId() == null || query.entityId().equals(e.entityId()))
                        .filter(e -> query.actor() == null || query.actor().equals(e.actor()))
                        .filter(e -> query.from() == null || !e.at().isBefore(query.from()))
                        .filter(e -> query.to() == null || e.at().isBefore(query.to()))
                        .toList(),
                ChangeSort::position,
                Comparator.comparingLong(Long::parseLong),
                page);
    }

    /** All events, oldest first. */
    public List<ChangeEvent> all() {
        return List.copyOf(this.events);
    }

    /** The kinds of all events of one type, oldest first. */
    public List<ChangeKind> kinds(final EntityType entityType) {
        return this.events.stream()
                .filter(e -> e.entityType() == entityType)
                .map(ChangeEvent::kind)
                .toList();
    }
}
