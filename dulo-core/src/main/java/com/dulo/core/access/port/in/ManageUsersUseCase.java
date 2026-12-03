package com.dulo.core.access.port.in;

import com.dulo.domain.access.AccessLevel;
import com.dulo.domain.access.Role;
import com.dulo.domain.shared.CursorPage;
import com.dulo.domain.shared.SortOrder;
import com.dulo.domain.user.User;
import com.dulo.domain.user.UserId;
import com.dulo.domain.user.UserSort;
import com.dulo.domain.user.UserStatus;

import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Lists users, changes their status and manually assigned roles, and deletes them. Needs the {@code
 * administration} feature: view to read, edit to change, delete to delete.
 */
public interface ManageUsersUseCase {

    /**
     * One page of the matching users, with how many match per status.
     *
     * @param sort what to sort by; users with the same value are sorted by id, in the same order
     * @param after the cursor of the previous page, which must come from a list with the same sort
     *     and order, or null for the first page
     * @param limit the page size, see {@link CursorPage#checkLimit(int)}
     * @throws IllegalArgumentException for an invalid cursor or limit, or a search longer than
     *     {@link com.dulo.core.shared.service.Searches#MAX_LENGTH}
     * @throws com.dulo.domain.access.AccessDeniedException if the caller may not view users
     */
    UserList users(
            UserId caller,
            UserFilter filter,
            UserSort sort,
            SortOrder order,
            @Nullable String after,
            int limit);

    /**
     * @throws com.dulo.domain.shared.NotFoundException if the user doesn't exist
     * @throws com.dulo.domain.access.AccessDeniedException if the caller may not view users
     */
    User user(UserId caller, UserId id);

    /**
     * Approves, disables or reactivates a user, or replaces their manual roles.
     *
     * @param expectedVersion the version the caller saw
     * @return the changed user
     * @throws com.dulo.domain.shared.NotFoundException if the user doesn't exist
     * @throws com.dulo.domain.shared.ConcurrentModificationException if the version is stale
     * @throws IllegalArgumentException for a change to the caller's own status, or a status other
     *     than active for the root user
     * @throws com.dulo.domain.access.AccessDeniedException if the caller may not edit users
     */
    User updateUser(UserId caller, UserId id, long expectedVersion, UserChange change);

    /**
     * Deletes a user who waits for approval or is disabled, and ends their sign-ins, so their
     * refresh tokens stop working. Their earlier changes stay in the history. If they sign in
     * again, they get a new account.
     *
     * @param expectedVersion the version the caller saw
     * @throws com.dulo.domain.shared.NotFoundException if the user doesn't exist
     * @throws com.dulo.domain.shared.ConcurrentModificationException if the version is stale
     * @throws UserActiveException if the user is active: disable them first
     * @throws IllegalArgumentException for the caller themselves or the root user
     * @throws com.dulo.domain.access.AccessDeniedException if the caller may not delete users
     */
    void deleteUser(UserId caller, UserId id, long expectedVersion);

    /**
     * What to change; null leaves a value as it is.
     *
     * @param status the new status
     * @param manualRoles the roles an administrator assigns, replacing the current ones. Roles from
     *     the identity provider's claims can't be changed here.
     */
    record UserChange(@Nullable UserStatus status, @Nullable Set<Role> manualRoles) {

        public UserChange {
            manualRoles = manualRoles == null ? null : Set.copyOf(manualRoles);
        }
    }

    /**
     * Which users to list. Null values don't filter.
     *
     * @param search words that the display name or the email must all contain, ignoring case and
     *     accents, and matching across Cyrillic and Latin letters
     * @param level only users whose highest role is this one
     * @param provider only users who sign in with the identity provider with this id
     * @param status only users with this status
     */
    record UserFilter(
            @Nullable String search,
            @Nullable AccessLevel level,
            @Nullable String provider,
            @Nullable UserStatus status) {

        /** No filter: all users. */
        public static UserFilter all() {
            return new UserFilter(null, null, null, null);
        }
    }

    /**
     * One page of users.
     *
     * @param counts how many users match every filter but the status, per status; every status is
     *     there, so without filters they are the totals
     */
    record UserList(CursorPage<User> page, Map<UserStatus, Long> counts) {

        public UserList {
            final Map<UserStatus, Long> found = counts;
            counts =
                    Arrays.stream(UserStatus.values())
                            .collect(
                                    Collectors.toUnmodifiableMap(
                                            Function.identity(),
                                            status -> found.getOrDefault(status, 0L)));
        }
    }
}
