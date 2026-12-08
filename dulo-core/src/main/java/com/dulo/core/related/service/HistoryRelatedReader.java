package com.dulo.core.related.service;

import com.dulo.core.access.port.out.UserRepository;
import com.dulo.core.access.service.Grant;
import com.dulo.core.access.service.UserFields;
import com.dulo.core.audit.port.in.HistoryPage;
import com.dulo.core.audit.port.out.ChangeEventRepository;
import com.dulo.core.audit.recording.FieldReader;
import com.dulo.core.audit.recording.RecordFields;
import com.dulo.core.audit.recording.Replay;
import com.dulo.core.audit.recording.RestorableFields;
import com.dulo.core.related.port.in.EventSummary;
import com.dulo.core.related.port.in.FamilySummary;
import com.dulo.core.related.port.in.PersonSummary;
import com.dulo.core.related.port.in.PlaceSummary;
import com.dulo.core.related.port.in.RecordIds;
import com.dulo.core.related.port.in.RelatedRecords;
import com.dulo.core.related.port.in.TreeSummary;
import com.dulo.core.related.port.in.UserSummary;
import com.dulo.core.tree.port.out.TreeSettingsRepository;
import com.dulo.domain.audit.ChangeEvent;
import com.dulo.domain.audit.EntityType;
import com.dulo.domain.audit.FieldChange;
import com.dulo.domain.event.Participant;
import com.dulo.domain.feature.Feature;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.tree.TreeId;
import com.dulo.domain.user.User;
import com.dulo.domain.user.UserId;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Names what a page of changes refers to: the users who made them, the records they changed and the
 * records their values name. Deleted records and users get the summary of their last state,
 * replayed from their history. Call it inside the use case's unit of work, so the page and its
 * summaries are one snapshot.
 */
public class HistoryRelatedReader {

    private final RelatedRecordsReader records;
    private final ChangeEventRepository events;
    private final UserRepository users;
    private final TreeSettingsRepository trees;
    private final RecordTypes types;

    public HistoryRelatedReader(
            final RelatedRecordsReader records,
            final ChangeEventRepository events,
            final UserRepository users,
            final TreeSettingsRepository trees,
            final RecordTypes types) {
        this.records = records;
        this.events = events;
        this.users = users;
        this.trees = trees;
        this.types = types;
    }

    /**
     * What the summaries of deleted records link to, as the summaries of existing ones come with:
     * the families' partners, the events' participants and the places around the places.
     */
    private static RecordIds linkedFrom(final RelatedRecords summaries) {
        final Set<PersonId> people = new HashSet<>();
        summaries.families().values().forEach(family -> people.addAll(family.partners()));
        summaries
                .events()
                .values()
                .forEach(event ->
                        event.participants().stream()
                                .map(Participant::person)
                                .forEach(people::add));
        final Set<PlaceId> places = new HashSet<>();
        summaries.places().values().stream()
                .map(PlaceSummary::enclosedBy)
                .filter(Objects::nonNull)
                .forEach(places::add);
        return new RecordIds(people, Set.of(), places, Set.of());
    }

    /**
     * The page with the names of what it refers to. Records of types the caller may not view are
     * left out, as {@link RelatedRecordsReader#summarize} leaves them out. The users are named to
     * anyone who may read the changes.
     *
     * @param grant the caller's access check
     */
    public HistoryPage page(final Grant grant, final CursorPage<ChangeEvent> changes) {
        return new HistoryPage(
                changes,
                this.related(grant, changes.items()),
                this.users(changes.items()),
                this.trees(changes.items()));
    }

    /**
     * The changed records, the records the changes name, and what their summaries link to. Deleted
     * records may link to more deleted records, such as a place in a deleted region, so each round
     * reads what the deleted records of the round before link to.
     */
    private RelatedRecords related(final Grant grant, final List<ChangeEvent> changes) {
        final Set<Feature> viewable = grant.viewable();
        RelatedRecords found = RelatedRecords.none();
        RecordIds wanted =
                RecordIds.union(changes.stream().map(this::named).toList()).viewableBy(viewable);
        while (!wanted.isEmpty()) {
            final RelatedRecords existing = this.records.summarize(grant, wanted);
            final RelatedRecords deleted = this.deleted(wanted.without(existing));
            found = found.with(existing).with(deleted);
            wanted = linkedFrom(deleted).viewableBy(viewable).without(found);
        }
        return found;
    }

    /** The record the change is about, the records its values name, and the links it removed. */
    private RecordIds named(final ChangeEvent change) {
        final List<RecordIds> named = new ArrayList<>();
        named.add(RecordIds.named(change.entityType(), change.entityId()));
        named.add(RecordIds.namedIn(change.removedLinks()));
        this.types
                .of(change.entityType())
                .ifPresent(fields -> {
                    final Map<String, Object> before = new HashMap<>();
                    final Map<String, Object> after = new HashMap<>();
                    for (final FieldChange field : change.changes()) {
                        if (field.before() != null) {
                            before.put(field.field(), field.before());
                        }
                        if (field.after() != null) {
                            after.put(field.field(), field.after());
                        }
                    }
                    named.add(fields.linkedRecords(before));
                    named.add(fields.linkedRecords(after));
                });
        return RecordIds.union(named);
    }

    /** The summaries of the records that are deleted, in their last state. */
    private RelatedRecords deleted(final RecordIds ids) {
        return new RelatedRecords(
                this.replayed(
                        ids.people(),
                        this.types.people(),
                        PersonSummary::deleted,
                        PersonSummary::id),
                this.replayed(
                        ids.families(),
                        this.types.families(),
                        FamilySummary::deleted,
                        FamilySummary::id),
                this.replayed(
                        ids.places(), this.types.places(), PlaceSummary::deleted, PlaceSummary::id),
                this.replayed(
                        ids.events(),
                        this.types.events(),
                        EventSummary::deleted,
                        EventSummary::id));
    }

    /**
     * The summaries of the records of one type that are deleted, from their histories, which are
     * read together. Records that aren't deleted, or never existed, are left out.
     */
    private <I, T, S> Map<I, S> replayed(
            final Set<I> ids,
            final RestorableFields<T> fields,
            final Function<T, S> summary,
            final Function<S, I> idOf) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        final Map<I, S> summaries = new HashMap<>();
        this.histories(fields, ids)
                .forEach((id, history) -> {
                    final S deleted =
                            summary.apply(fields.fromFields(id, Replay.beforeDeletion(history)));
                    summaries.put(idOf.apply(deleted), deleted);
                });
        return summaries;
    }

    /**
     * The users who made the changes and the users the changes are about. Deleted users have the
     * name they had last.
     */
    private Map<UserId, UserSummary> users(final List<ChangeEvent> changes) {
        final Set<UserId> ids = new LinkedHashSet<>();
        for (final ChangeEvent change : changes) {
            ids.add(change.actor());
            if (change.entityType() == EntityType.USER) {
                ids.add(UserId.parse(change.entityId()));
            }
        }
        if (ids.isEmpty()) {
            return Map.of();
        }
        final Map<UserId, UserSummary> users = new HashMap<>();
        for (final User user : this.users.findAll(ids)) {
            users.put(user.id(), new UserSummary(user.id(), user.displayName(), false));
        }
        ids.removeAll(users.keySet());
        if (!ids.isEmpty()) {
            this.histories(UserFields.INSTANCE, ids)
                    .forEach((id, history) -> {
                        final UserId user = UserId.parse(id);
                        users.put(
                                user,
                                new UserSummary(
                                        user,
                                        FieldReader.optionalText(
                                                Replay.beforeDeletion(history),
                                                UserFields.DISPLAY_NAME),
                                        true));
                    });
        }
        return users;
    }

    /** The tree, if the changes are about it. */
    private Map<TreeId, TreeSummary> trees(final List<ChangeEvent> changes) {
        final Set<String> ids = new HashSet<>();
        for (final ChangeEvent change : changes) {
            if (change.entityType() == EntityType.TREE) {
                ids.add(change.entityId());
            }
        }
        if (ids.isEmpty()) {
            return Map.of();
        }
        return this.trees
                .find()
                .filter(tree -> ids.contains(tree.id().toString()))
                .map(tree -> Map.of(tree.id(), new TreeSummary(tree.id(), tree.name())))
                .orElse(Map.of());
    }

    /** The histories of the records of the type that are deleted, read together. */
    private Map<String, List<ChangeEvent>> histories(
            final RecordFields<?> fields, final Set<?> ids) {
        final Map<String, List<ChangeEvent>> deleted = new HashMap<>();
        this.events
                .histories(fields.entityType(), ids.stream().map(Object::toString).toList())
                .forEach((id, history) -> {
                    if (Replay.lastDeletion(history) != null) {
                        deleted.put(id, history);
                    }
                });
        return deleted;
    }
}
