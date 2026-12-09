package com.dulo.core.access.port.out;

import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.user.ExternalIdentity;
import com.dulo.domain.user.User;
import com.dulo.domain.user.UserId;
import com.dulo.domain.user.UserQuery;
import com.dulo.domain.user.UserSort;
import com.dulo.domain.user.UserStatus;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Stores the users of this instance. */
public interface UserRepository {

    /**
     * The matching users, in the page's order, read with its {@link PageRequest#readLimit()}, and
     * how many match on all pages.
     */
    PageRequest.Found<User> find(UserQuery query, PageRequest<UserSort> page);

    /** How many users match, per status; statuses without users may be missing. */
    Map<UserStatus, Long> countByStatus(UserQuery query);

    Optional<User> findById(UserId id);

    /** The users with these ids, in any order; ids without a user are left out. */
    List<User> findAll(Collection<UserId> ids);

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
