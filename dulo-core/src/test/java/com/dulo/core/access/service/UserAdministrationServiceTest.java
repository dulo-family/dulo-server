package com.dulo.core.access.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dulo.core.access.port.in.ManageUsersUseCase.UserChange;
import com.dulo.core.access.port.in.ManageUsersUseCase.UserFilter;
import com.dulo.core.access.port.in.ManageUsersUseCase.UserList;
import com.dulo.core.access.port.in.UserActiveException;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.core.testing.DirectUnitOfWork;
import com.dulo.core.testing.InMemoryChangeEvents;
import com.dulo.core.testing.InMemoryTrees;
import com.dulo.core.testing.InMemoryUsers;
import com.dulo.core.testing.Users;
import com.dulo.domain.access.AccessDeniedException;
import com.dulo.domain.access.AccessLevel;
import com.dulo.domain.access.Role;
import com.dulo.domain.audit.ChangeKind;
import com.dulo.domain.audit.FieldChange;
import com.dulo.domain.feature.FeatureOverrides;
import com.dulo.domain.shared.ConcurrentModificationException;
import com.dulo.domain.shared.NotFoundException;
import com.dulo.domain.shared.SortOrder;
import com.dulo.domain.user.ExternalIdentity;
import com.dulo.domain.user.User;
import com.dulo.domain.user.UserId;
import com.dulo.domain.user.UserSort;
import com.dulo.domain.user.UserStatus;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

class UserAdministrationServiceTest {

    private static final UserSort OLDEST_FIRST = UserSort.FIRST_SIGN_IN;
    private static final SortOrder ASC = SortOrder.ASC;

    private final InMemoryUsers users = new InMemoryUsers();
    private final InMemoryChangeEvents events = new InMemoryChangeEvents();
    private final List<UserId> signedOut = new ArrayList<>();
    private final UserAdministrationService service =
            new UserAdministrationService(
                    this.users,
                    new AccessPolicy(this.users, new InMemoryTrees(null), FeatureOverrides::none),
                    this.events.recorder(),
                    this.signedOut::add,
                    new DirectUnitOfWork());
    private final UserId admin = this.users.save(Users.user(UserStatus.ACTIVE, Role.ADMIN)).id();

    @Test
    void administratorsListAndReadUsers() {
        final User pending = this.users.save(Users.user(UserStatus.PENDING));

        assertThat(
                        this.service
                                .users(
                                        this.admin,
                                        UserFilter.all(),
                                        PageRequest.of(OLDEST_FIRST, ASC, null, 50))
                                .page()
                                .items())
                .extracting(User::id)
                .containsExactly(this.admin, pending.id());
        assertThat(this.service.user(this.admin, pending.id())).isEqualTo(pending);
        assertThatThrownBy(() -> this.service.user(this.admin, UserId.newId()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void usersAreListedInPagesWithCountsPerStatus() {
        final User pending = this.users.save(Users.user(UserStatus.PENDING));
        final User disabled = this.users.save(Users.user(UserStatus.DISABLED, Role.VIEWER));

        final UserList first =
                this.service.users(
                        this.admin, UserFilter.all(), PageRequest.of(OLDEST_FIRST, ASC, null, 2));
        assertThat(first.page().items())
                .extracting(User::id)
                .containsExactly(this.admin, pending.id());
        final UserList second =
                this.service.users(
                        this.admin,
                        UserFilter.all(),
                        PageRequest.of(OLDEST_FIRST, ASC, first.page().next(), 2));
        assertThat(second.page().items()).extracting(User::id).containsExactly(disabled.id());
        assertThat(second.page().next()).isNull();
        // Without filters, the counts are the totals, on every page.
        assertThat(second.counts())
                .isEqualTo(
                        Map.of(
                                UserStatus.ACTIVE, 1L,
                                UserStatus.PENDING, 1L,
                                UserStatus.DISABLED, 1L));
        assertThatThrownBy(() ->
                        this.service.users(
                                this.admin,
                                UserFilter.all(),
                                PageRequest.of(OLDEST_FIRST, ASC, "nonsense", 2)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                        this.service.users(
                                this.admin,
                                UserFilter.all(),
                                PageRequest.of(OLDEST_FIRST, ASC, null, 0)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void usersAreSortedEitherWay() {
        final User zora = this.users.save(this.signedIn("Zora", "2026-11-13T10:00:00Z"));
        final User ana = this.users.save(this.signedIn("Ána", "2026-11-15T10:00:00Z"));
        final User boris = this.users.save(this.signedIn("Борис", "2026-11-14T10:00:00Z"));
        final UserFilter mine = new UserFilter(null, AccessLevel.VIEWER, null, null);

        assertThat(this.ids(mine, UserSort.FIRST_SIGN_IN, SortOrder.DESC))
                .containsExactly(boris.id(), ana.id(), zora.id());
        // Latin without accents, then Cyrillic.
        assertThat(this.ids(mine, UserSort.NAME, SortOrder.ASC))
                .containsExactly(ana.id(), zora.id(), boris.id());
        assertThat(this.ids(mine, UserSort.LAST_SIGN_IN, SortOrder.DESC))
                .containsExactly(ana.id(), boris.id(), zora.id());
        // Pages go on in the same sort and order, and only there.
        final UserList first =
                this.service.users(
                        this.admin,
                        mine,
                        PageRequest.of(UserSort.LAST_SIGN_IN, SortOrder.ASC, null, 1));
        assertThat(
                        this.service
                                .users(
                                        this.admin,
                                        mine,
                                        PageRequest.of(
                                                UserSort.LAST_SIGN_IN,
                                                SortOrder.ASC,
                                                first.page().next(),
                                                2))
                                .page()
                                .items())
                .extracting(User::id)
                .containsExactly(boris.id(), ana.id());
        assertThatThrownBy(() ->
                        this.service.users(
                                this.admin,
                                mine,
                                PageRequest.of(
                                        UserSort.NAME, SortOrder.ASC, first.page().next(), 2)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void usersAreFilteredAndCountedWithoutTheStatus() {
        final User ivan =
                this.users.save(
                        User.register(
                                new ExternalIdentity("google", "ivan"),
                                "ivan@example.com",
                                "Иван Петров",
                                UserStatus.PENDING,
                                Set.of(Role.VIEWER),
                                Instant.parse("2026-11-13T10:00:00Z")));
        final User ivana =
                this.users.save(
                        User.register(
                                new ExternalIdentity("keycloak", "ivana"),
                                null,
                                "Ivána Petrova",
                                UserStatus.DISABLED,
                                Set.of(),
                                Instant.parse("2026-11-14T10:00:00Z")));

        final UserList bySearch =
                this.service.users(
                        this.admin,
                        new UserFilter("ПЕТРОВ", null, null, UserStatus.PENDING),
                        PageRequest.of(OLDEST_FIRST, ASC, null, 50));
        assertThat(bySearch.page().items()).extracting(User::id).containsExactly(ivan.id());
        // The counts follow the search, not the status.
        assertThat(bySearch.counts())
                .isEqualTo(
                        Map.of(
                                UserStatus.ACTIVE, 0L,
                                UserStatus.PENDING, 1L,
                                UserStatus.DISABLED, 1L));
        assertThat(
                        this.service
                                .users(
                                        this.admin,
                                        new UserFilter("ivana", null, null, null),
                                        PageRequest.of(OLDEST_FIRST, ASC, null, 50))
                                .page()
                                .items())
                .extracting(User::id)
                .containsExactly(ivana.id());
        assertThat(
                        this.service
                                .users(
                                        this.admin,
                                        new UserFilter(null, AccessLevel.NONE, null, null),
                                        PageRequest.of(OLDEST_FIRST, ASC, null, 50))
                                .page()
                                .items())
                .extracting(User::id)
                .containsExactly(ivana.id());
        assertThat(
                        this.service
                                .users(
                                        this.admin,
                                        new UserFilter(null, null, "google", null),
                                        PageRequest.of(OLDEST_FIRST, ASC, null, 50))
                                .page()
                                .items())
                .extracting(User::id)
                .containsExactly(ivan.id());
        assertThatThrownBy(() ->
                        this.service.users(
                                this.admin,
                                new UserFilter("x".repeat(101), null, null, null),
                                PageRequest.of(OLDEST_FIRST, ASC, null, 50)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void administratorsApproveUsersAndAssignRoles() {
        final User pending = this.users.save(Users.user(UserStatus.PENDING));

        final User approved =
                this.service.updateUser(
                        this.admin,
                        pending.id(),
                        pending.version(),
                        new UserChange(UserStatus.ACTIVE, Set.of(Role.EDITOR)));

        assertThat(approved.status()).isEqualTo(UserStatus.ACTIVE);
        assertThat(approved.manualRoles()).containsExactly(Role.EDITOR);
        assertThat(approved.version()).isEqualTo(pending.version() + 1);
        // Null leaves a value as it is.
        final User unchanged =
                this.service.updateUser(
                        this.admin, pending.id(), approved.version(), new UserChange(null, null));
        assertThat(unchanged.status()).isEqualTo(UserStatus.ACTIVE);
        assertThat(unchanged.manualRoles()).containsExactly(Role.EDITOR);
        // A change that changes nothing leaves no event.
        assertThat(this.events.all())
                .singleElement()
                .satisfies(event -> {
                    assertThat(event.kind()).isEqualTo(ChangeKind.CHANGED);
                    assertThat(event.entityId()).isEqualTo(pending.id().toString());
                    assertThat(event.changes())
                            .containsExactly(
                                    new FieldChange("status", "pending", "active"),
                                    new FieldChange("manualRoles", List.of(), List.of("editor")));
                });
    }

    @Test
    void rejectsInvalidChanges() {
        final User other = this.users.save(Users.user(UserStatus.ACTIVE));
        final User root = this.users.save(Users.user(UserStatus.ACTIVE).asRoot());
        final long adminVersion = this.users.findById(this.admin).orElseThrow().version();

        assertThatThrownBy(() ->
                        this.service.updateUser(
                                this.admin,
                                this.admin,
                                adminVersion,
                                new UserChange(UserStatus.DISABLED, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("your own status");
        assertThatThrownBy(() ->
                        this.service.updateUser(
                                this.admin,
                                root.id(),
                                root.version(),
                                new UserChange(UserStatus.DISABLED, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("root");
        assertThatThrownBy(() ->
                        this.service.updateUser(
                                this.admin,
                                other.id(),
                                other.version() + 1,
                                new UserChange(UserStatus.DISABLED, null)))
                .isInstanceOf(ConcurrentModificationException.class);
        assertThatThrownBy(() ->
                        this.service.updateUser(
                                this.admin, UserId.newId(), 0, new UserChange(null, null)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void administratorsDeleteUsersWhoWaitOrAreDisabled() {
        final User pending = this.users.save(Users.user(UserStatus.PENDING));
        final User disabled = this.users.save(Users.user(UserStatus.DISABLED, Role.EDITOR));

        this.service.deleteUser(this.admin, pending.id(), pending.version());
        this.service.deleteUser(this.admin, disabled.id(), disabled.version());

        assertThat(this.users.findById(pending.id())).isEmpty();
        assertThat(this.users.findById(disabled.id())).isEmpty();
        assertThat(this.signedOut).containsExactly(pending.id(), disabled.id());
        // The deletion is recorded with every field, so the history shows who it was.
        assertThat(this.events.all())
                .last()
                .satisfies(event -> {
                    assertThat(event.kind()).isEqualTo(ChangeKind.DELETED);
                    assertThat(event.actor()).isEqualTo(this.admin);
                    assertThat(event.entityId()).isEqualTo(disabled.id().toString());
                    assertThat(event.changes())
                            .contains(
                                    new FieldChange("status", "disabled", null),
                                    new FieldChange("manualRoles", List.of("editor"), null));
                });
    }

    @Test
    void rejectsInvalidDeletions() {
        final User active = this.users.save(Users.user(UserStatus.ACTIVE));
        final User root = this.users.save(Users.user(UserStatus.ACTIVE).asRoot());
        final User disabled = this.users.save(Users.user(UserStatus.DISABLED));
        final long adminVersion = this.users.findById(this.admin).orElseThrow().version();

        assertThatThrownBy(() -> this.service.deleteUser(this.admin, active.id(), active.version()))
                .isInstanceOf(UserActiveException.class)
                .hasMessageContaining("Disable them");
        assertThatThrownBy(() -> this.service.deleteUser(this.admin, this.admin, adminVersion))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("yourself");
        assertThatThrownBy(() -> this.service.deleteUser(this.admin, root.id(), root.version()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("root");
        assertThatThrownBy(() ->
                        this.service.deleteUser(this.admin, disabled.id(), disabled.version() + 1))
                .isInstanceOf(ConcurrentModificationException.class);
        assertThatThrownBy(() -> this.service.deleteUser(this.admin, UserId.newId(), 0))
                .isInstanceOf(NotFoundException.class);
        // Deleting needs the administration.
        final User editor = this.users.save(Users.user(UserStatus.ACTIVE, Role.EDITOR));
        assertThatThrownBy(() ->
                        this.service.deleteUser(editor.id(), disabled.id(), disabled.version()))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(this.users.findById(disabled.id())).isPresent();
        assertThat(this.events.all()).isEmpty();
        assertThat(this.signedOut).isEmpty();
    }

    @Test
    void administratorsManageEachOther() {
        final User other = this.users.save(Users.user(UserStatus.ACTIVE, Role.ADMIN));

        final User disabled =
                this.service.updateUser(
                        other.id(),
                        this.admin,
                        this.users.findById(this.admin).orElseThrow().version(),
                        new UserChange(UserStatus.DISABLED, Set.of(Role.VIEWER)));
        this.service.deleteUser(other.id(), disabled.id(), disabled.version());

        assertThat(this.users.findById(this.admin)).isEmpty();
    }

    @Test
    void onlyAdministratorsManageUsers() {
        final User viewer = this.users.save(Users.user(UserStatus.ACTIVE, Role.VIEWER));

        assertThatThrownBy(() ->
                        this.service.users(
                                viewer.id(),
                                UserFilter.all(),
                                PageRequest.of(OLDEST_FIRST, ASC, null, 50)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> this.service.user(viewer.id(), this.admin))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() ->
                        this.service.updateUser(
                                viewer.id(),
                                viewer.id(),
                                viewer.version(),
                                new UserChange(null, Set.of(Role.ADMIN))))
                .isInstanceOf(AccessDeniedException.class);
    }

    private User signedIn(final String displayName, final String at) {
        return User.register(
                new ExternalIdentity("test", displayName),
                null,
                displayName,
                UserStatus.ACTIVE,
                Set.of(Role.VIEWER),
                Instant.parse(at));
    }

    private List<UserId> ids(final UserFilter filter, final UserSort sort, final SortOrder order) {
        return this.service
                .users(this.admin, filter, PageRequest.of(sort, order, null, 50))
                .page()
                .items()
                .stream()
                .map(User::id)
                .toList();
    }
}
