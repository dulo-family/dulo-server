package com.dulo.core.access.service;

import com.dulo.core.access.port.in.ManageUsersUseCase;
import com.dulo.core.access.port.in.UserActiveException;
import com.dulo.core.access.port.out.UserRepository;
import com.dulo.core.audit.recording.ChangeRecorder;
import com.dulo.core.identity.port.out.SignInsPort;
import com.dulo.core.shared.port.out.UnitOfWork;
import com.dulo.core.shared.service.Cursors;
import com.dulo.core.shared.service.Searches;
import com.dulo.domain.access.Access;
import com.dulo.domain.access.Role;
import com.dulo.domain.feature.Feature;
import com.dulo.domain.shared.ConcurrentModificationException;
import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.shared.NotFoundException;
import com.dulo.domain.shared.PagePosition;
import com.dulo.domain.shared.SearchText;
import com.dulo.domain.shared.SortOrder;
import com.dulo.domain.user.User;
import com.dulo.domain.user.UserId;
import com.dulo.domain.user.UserQuery;
import com.dulo.domain.user.UserSort;
import com.dulo.domain.user.UserStatus;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Set;

public class UserAdministrationService implements ManageUsersUseCase {

    private final UserRepository users;
    private final AccessPolicy accessPolicy;
    private final ChangeRecorder recorder;
    private final SignInsPort signIns;
    private final UnitOfWork unitOfWork;

    public UserAdministrationService(
            final UserRepository users,
            final AccessPolicy accessPolicy,
            final ChangeRecorder recorder,
            final SignInsPort signIns,
            final UnitOfWork unitOfWork) {
        this.users = users;
        this.accessPolicy = accessPolicy;
        this.recorder = recorder;
        this.signIns = signIns;
        this.unitOfWork = unitOfWork;
    }

    private static void checkVersion(final User user, final long expectedVersion) {
        if (user.version() != expectedVersion) {
            throw new ConcurrentModificationException(
                    "User", user.id(), expectedVersion, user.version());
        }
    }

    private static User withStatus(
            final UserId caller, final User user, final @Nullable UserStatus status) {
        if (status == null || status == user.status()) {
            return user;
        }
        if (user.id().equals(caller)) {
            // Disabling yourself locks you out; the next administrator would have to undo it.
            throw new IllegalArgumentException("You can't change your own status");
        }
        if (user.root()) {
            throw new IllegalArgumentException("The root user is always active");
        }
        return user.withStatus(status);
    }

    @Override
    public UserList users(
            final UserId caller,
            final UserFilter filter,
            final UserSort sort,
            final SortOrder order,
            final @Nullable String after,
            final int limit) {
        CursorPage.checkLimit(limit);
        final PagePosition position = Cursors.decodePosition(after, sort.key(), order.key());
        final UserQuery query =
                new UserQuery(
                        SearchText.terms(Searches.normalize(filter.search())),
                        filter.level(),
                        filter.provider(),
                        filter.status());
        return this.unitOfWork.read(() -> {
            this.accessPolicy.require(caller, Feature.ADMINISTRATION, Access.VIEW);
            // One more than asked tells whether there is a next page.
            final CursorPage<User> page =
                    Cursors.page(
                            this.users.find(query, sort, order, position, limit + 1),
                            limit,
                            user -> new PagePosition(sort.sortKey(user), user.id().value()),
                            sort.key(),
                            order.key());
            // The counts ignore the status, so a client shows them on its status tabs.
            return new UserList(page, this.users.countByStatus(query.withAnyStatus()));
        });
    }

    @Override
    public User user(final UserId caller, final UserId id) {
        return this.unitOfWork.read(() -> {
            this.accessPolicy.require(caller, Feature.ADMINISTRATION, Access.VIEW);
            return this.find(id);
        });
    }

    @Override
    public User updateUser(
            final UserId caller,
            final UserId id,
            final long expectedVersion,
            final UserChange change) {
        return this.unitOfWork.write(() -> {
            this.accessPolicy.require(caller, Feature.ADMINISTRATION, Access.EDIT);
            final User user = this.find(id);
            checkVersion(user, expectedVersion);
            final Set<Role> manualRoles = change.manualRoles();
            final User withStatus = withStatus(caller, user, change.status());
            final User changed =
                    this.users.save(
                            manualRoles == null
                                    ? withStatus
                                    : withStatus.withManualRoles(manualRoles));
            this.recorder.changeSet(caller).changed(UserFields.INSTANCE, user, changed);
            return changed;
        });
    }

    @Override
    public void deleteUser(final UserId caller, final UserId id, final long expectedVersion) {
        this.unitOfWork.write(() -> {
            this.accessPolicy.require(caller, Feature.ADMINISTRATION, Access.DELETE);
            final User user = this.find(id);
            checkVersion(user, expectedVersion);
            // Both are always active; say why instead of asking to disable them first.
            if (user.id().equals(caller)) {
                throw new IllegalArgumentException("You can't delete yourself");
            }
            if (user.root()) {
                throw new IllegalArgumentException("The root user can't be deleted");
            }
            if (user.status() == UserStatus.ACTIVE) {
                throw new UserActiveException(id);
            }
            this.users.delete(user);
            this.recorder.changeSet(caller).deleted(UserFields.INSTANCE, user, List.of());
            return user;
        });
        // After the commit: a sign-in that ends while the deletion rolls back would be lost.
        this.signIns.endAll(id);
    }

    private User find(final UserId id) {
        return this.users.findById(id).orElseThrow(() -> new NotFoundException("User", id));
    }
}
