package com.dulo.core.access.port.out;

import com.dulo.domain.shared.PagePosition;
import com.dulo.domain.shared.SortOrder;
import com.dulo.domain.user.ExternalIdentity;
import com.dulo.domain.user.User;
import com.dulo.domain.user.UserId;
import com.dulo.domain.user.UserQuery;
import com.dulo.domain.user.UserSort;
import com.dulo.domain.user.UserStatus;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Stores the users of this instance. */
public interface UserRepository {

    /**
     * The matching users, sorted, and then by id in the same order.
     *
     * @param after only users after this position: the {@link UserSort#sortKey sort key} and the id
     *     of the last user of the previous page
     * @param limit the most users to return
     */
    List<User> find(
            UserQuery query,
            UserSort sort,
            SortOrder order,
            @Nullable PagePosition after,
            int limit);

    /** How many users match, per status; statuses without users may be missing. */
    Map<UserStatus, Long> countByStatus(UserQuery query);

    Optional<User> findById(UserId id);

    Optional<User> findByExternalIdentity(ExternalIdentity identity);

    /** Whether a root user exists, i.e. the initial setup is done. */
    boolean existsRoot();

    /**
     * Inserts a new user or updates an existing one.
     *
     * @return the stored user with its new version
     * @throws com.dulo.domain.shared.ConcurrentModificationException if {@code user.version()} is
     *     stale
     */
    User save(User user);

    /**
     * Deletes a user and their roles.
     *
     * @throws com.dulo.domain.shared.ConcurrentModificationException if {@code user.version()} is
     *     stale
     */
    void delete(User user);
}
