package com.dulo.core.audit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dulo.core.access.service.AccessPolicy;
import com.dulo.core.access.service.UserFields;
import com.dulo.core.audit.port.in.HistoryPage;
import com.dulo.core.audit.port.in.QueryAuditLogUseCase.AuditFilter;
import com.dulo.core.audit.recording.ChangeSet;
import com.dulo.core.person.service.PersonFields;
import com.dulo.core.related.port.in.RelatedRecords;
import com.dulo.core.related.port.in.TreeSummary;
import com.dulo.core.related.port.in.UserSummary;
import com.dulo.core.related.service.HistoryRelatedReader;
import com.dulo.core.related.service.RelatedRecordsReader;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.core.testing.DirectUnitOfWork;
import com.dulo.core.testing.Genealogy;
import com.dulo.core.testing.InMemoryChangeEvents;
import com.dulo.core.testing.InMemoryTrees;
import com.dulo.core.testing.InMemoryUsers;
import com.dulo.core.testing.Users;
import com.dulo.core.tree.service.TreeFields;
import com.dulo.domain.access.AccessDeniedException;
import com.dulo.domain.access.Role;
import com.dulo.domain.audit.ChangeEvent;
import com.dulo.domain.audit.ChangeSort;
import com.dulo.domain.audit.EntityType;
import com.dulo.domain.feature.Feature;
import com.dulo.domain.feature.FeatureOverrides;
import com.dulo.domain.person.NameType;
import com.dulo.domain.person.Person;
import com.dulo.domain.person.PersonName;
import com.dulo.domain.person.Sex;
import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.shared.SortOrder;
import com.dulo.domain.tree.TreeSettings;
import com.dulo.domain.user.User;
import com.dulo.domain.user.UserId;
import com.dulo.domain.user.UserStatus;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

class AuditLogServiceTest {

    private static final Instant RECORDED = Instant.parse("2026-11-17T10:00:00Z");

    private final InMemoryUsers users = new InMemoryUsers();
    private final InMemoryTrees trees =
            new InMemoryTrees(TreeSettings.create("The Smiths", null, Set.of(Feature.AUDIT_LOG)));
    private final InMemoryChangeEvents events = new InMemoryChangeEvents();
    private final AuditLogService service =
            new AuditLogService(
                    this.events,
                    new AccessPolicy(this.users, this.trees, FeatureOverrides::none),
                    new HistoryRelatedReader(
                            new RelatedRecordsReader((_, _, _) -> RelatedRecords.none()),
                            this.events,
                            this.users,
                            this.trees,
                            Genealogy.RECORD_TYPES),
                    new DirectUnitOfWork());
    private final UserId admin =
            this.users.save(Users.named("Margaret Smith", UserStatus.ACTIVE, Role.ADMIN)).id();
    private final UserId editor =
            this.users.save(Users.named("Łukasz Wójcik", UserStatus.ACTIVE, Role.EDITOR)).id();

    private final List<User> newUsers =
            Stream.of(Role.values()).map(role -> Users.user(UserStatus.ACTIVE, role)).toList();

    /** Records four new users by the admin and a tree change by the editor, 5 events in all. */
    private void recordSomeChanges() {
        final ChangeSet byAdmin = this.events.recorder().changeSet(this.admin);
        this.newUsers.forEach(user -> byAdmin.created(UserFields.INSTANCE, user));
        final TreeSettings tree = this.trees.find().orElseThrow();
        this.events
                .recorder()
                .changeSet(this.editor)
                .changed(
                        TreeFields.INSTANCE,
                        tree,
                        new TreeSettings(tree.id(), "Renamed", null, Set.of(), 1));
    }

    @Test
    void pagesNewestFirst() {
        this.recordSomeChanges();

        final CursorPage<ChangeEvent> first =
                this.service
                        .changes(
                                this.admin,
                                AuditFilter.all(),
                                PageRequest.of(ChangeSort.TIME, SortOrder.DESC, null, 2))
                        .changes();
        final CursorPage<ChangeEvent> second =
                this.service
                        .changes(
                                this.admin,
                                AuditFilter.all(),
                                PageRequest.of(ChangeSort.TIME, SortOrder.DESC, first.next(), 2))
                        .changes();
        final CursorPage<ChangeEvent> last =
                this.service
                        .changes(
                                this.admin,
                                AuditFilter.all(),
                                PageRequest.of(ChangeSort.TIME, SortOrder.DESC, second.next(), 2))
                        .changes();

        assertThat(first.items()).extracting(ChangeEvent::sequence).containsExactly(5L, 4L);
        assertThat(second.items()).extracting(ChangeEvent::sequence).containsExactly(3L, 2L);
        assertThat(last.items()).extracting(ChangeEvent::sequence).containsExactly(1L);
        assertThat(last.next()).isNull();
        // A page that is exactly full has no next page either.
        assertThat(
                        this.service
                                .changes(
                                        this.admin,
                                        AuditFilter.all(),
                                        PageRequest.of(ChangeSort.TIME, SortOrder.DESC, null, 5))
                                .changes()
                                .next())
                .isNull();
    }

    @Test
    void filtersByTypeIdActorAndTime() {
        this.recordSomeChanges();

        final String userId = UserFields.INSTANCE.id(this.newUsers.getFirst());
        assertThat(this.page(new AuditFilter(EntityType.USER, userId, null, null, null)))
                .singleElement()
                .satisfies(event -> assertThat(event.entityId()).isEqualTo(userId));
        assertThat(this.page(new AuditFilter(null, null, this.editor, null, null)))
                .singleElement()
                .satisfies(event -> assertThat(event.entityType()).isEqualTo(EntityType.TREE));
        assertThat(this.page(new AuditFilter(null, null, null, RECORDED, null))).hasSize(5);
        assertThat(this.page(new AuditFilter(null, null, null, null, RECORDED))).isEmpty();
        assertThatThrownBy(() -> new AuditFilter(null, null, null, RECORDED, RECORDED))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void onlyAdministratorsSeeAdministrativeChanges() {
        this.recordSomeChanges();

        // The editor may view the audit log, but not the administration.
        assertThat(
                        this.service
                                .changes(
                                        this.editor,
                                        AuditFilter.all(),
                                        PageRequest.of(ChangeSort.TIME, SortOrder.DESC, null, 50))
                                .changes()
                                .items())
                .isEmpty();
        assertThatThrownBy(() ->
                        this.service.changes(
                                this.editor,
                                new AuditFilter(EntityType.TREE, null, null, null, null),
                                PageRequest.of(ChangeSort.TIME, SortOrder.DESC, null, 50)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(
                        this.service.changes(
                                this.editor,
                                new AuditFilter(EntityType.PERSON, null, null, null, null),
                                PageRequest.of(ChangeSort.TIME, SortOrder.DESC, null, 50)))
                .extracting(page -> page.changes().items())
                .isEqualTo(List.of());
    }

    @Test
    void namesTheActorsTheUsersAndTheTree() {
        this.recordSomeChanges();
        final User leaving =
                this.users.save(Users.named("Jürgen Müller", UserStatus.DISABLED, Role.VIEWER));
        final ChangeSet changes = this.events.recorder().changeSet(this.admin);
        changes.created(UserFields.INSTANCE, leaving);
        this.users.delete(leaving);
        changes.deleted(UserFields.INSTANCE, leaving, List.of());

        final HistoryPage page =
                this.service.changes(
                        this.admin,
                        AuditFilter.all(),
                        PageRequest.of(ChangeSort.TIME, SortOrder.DESC, null, 50));

        final TreeSettings tree = this.trees.find().orElseThrow();
        assertThat(page.users())
                .containsEntry(this.admin, new UserSummary(this.admin, "Margaret Smith", false))
                .containsEntry(this.editor, new UserSummary(this.editor, "Łukasz Wójcik", false))
                // A deleted user keeps the name they had last.
                .containsEntry(leaving.id(), new UserSummary(leaving.id(), "Jürgen Müller", true))
                // Users who are neither stored nor deleted are left out.
                .doesNotContainKey(this.newUsers.getFirst().id())
                .hasSize(3);
        assertThat(page.trees())
                .containsExactly(Map.entry(tree.id(), new TreeSummary(tree.id(), "The Smiths")));
        assertThat(page.related()).isEqualTo(RelatedRecords.none());
    }

    @Test
    void namesTheActorsToEditorsToo() {
        this.recordSomeChanges();
        this.events
                .recorder()
                .changeSet(this.admin)
                .created(
                        PersonFields.INSTANCE,
                        Person.create(
                                List.of(PersonName.of(NameType.BIRTH, "Ana", "Popescu")),
                                Sex.FEMALE,
                                null));

        final HistoryPage page =
                this.service.changes(
                        this.editor,
                        AuditFilter.all(),
                        PageRequest.of(ChangeSort.TIME, SortOrder.DESC, null, 50));

        assertThat(page.changes().items())
                .extracting(ChangeEvent::entityType)
                .containsExactly(EntityType.PERSON);
        assertThat(page.users())
                .containsExactly(
                        Map.entry(
                                this.admin, new UserSummary(this.admin, "Margaret Smith", false)));
        // The tree's feature for people is off.
        assertThat(page.related()).isEqualTo(RelatedRecords.none());
        assertThat(page.trees()).isEmpty();
    }

    @Test
    void needsTheAuditLogFeatureAValidCursorAndLimit() {
        final UserId viewer = this.users.save(Users.user(UserStatus.ACTIVE, Role.VIEWER)).id();

        assertThatThrownBy(() ->
                        this.service.changes(
                                viewer,
                                AuditFilter.all(),
                                PageRequest.of(ChangeSort.TIME, SortOrder.DESC, null, 50)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() ->
                        this.service.changes(
                                this.admin,
                                AuditFilter.all(),
                                PageRequest.of(ChangeSort.TIME, SortOrder.DESC, "x!", 50)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        this.service.changes(
                                this.admin,
                                AuditFilter.all(),
                                PageRequest.of(ChangeSort.TIME, SortOrder.DESC, null, 0)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private List<ChangeEvent> page(final AuditFilter filter) {
        return this.service
                .changes(
                        this.admin,
                        filter,
                        PageRequest.of(ChangeSort.TIME, SortOrder.DESC, null, 50))
                .changes()
                .items();
    }
}
