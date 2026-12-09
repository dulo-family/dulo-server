package com.dulo.core.testing;

import com.dulo.core.access.port.out.UserRepository;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.shared.ConcurrentModificationException;
import com.dulo.domain.shared.PagePosition;
import com.dulo.domain.shared.SortOrder;
import com.dulo.domain.user.ExternalIdentity;
import com.dulo.domain.user.User;
import com.dulo.domain.user.UserId;
import com.dulo.domain.user.UserQuery;
import com.dulo.domain.user.UserSort;
import com.dulo.domain.user.UserStatus;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Keeps users in a map and checks versions like the real adapter. */
public final class InMemoryUsers implements UserRepository {

    private final Map<UserId, User> users = new LinkedHashMap<>();

    /**
     * Sorts like the real adapter, except that users added earlier stand in for lower ids, since
     * test ids made in the same millisecond are in random order.
     */
    @Override
    public PageRequest.Found<User> find(final UserQuery query, final PageRequest<UserSort> page) {
        final List<User> sorted = new ArrayList<>(this.users.values());
        switch (page.sort()) {
            case FIRST_SIGN_IN -> {}
            case NAME -> sorted.sort(Comparator.comparing(User::sortName));
            case LAST_SIGN_IN -> sorted.sort(Comparator.comparing(User::lastSignIn));
        }
        if (page.order() == SortOrder.DESC) {
            Collections.reverse(sorted);
        }
        final PagePosition after = page.after();
        final int start =
                after == null
                        ? 0
                        : sorted.stream().map(u -> u.id().value()).toList().indexOf(after.id()) + 1;
        return new PageRequest.Found<>(
                sorted.subList(start, sorted.size()).stream()
                        .filter(query::matches)
                        .limit(page.readLimit())
                        .toList(),
                sorted.stream().filter(query::matches).count());
    }

    @Override
    public Map<UserStatus, Long> countByStatus(final UserQuery query) {
        return this.users.values().stream()
                .filter(query::matches)
                .collect(Collectors.groupingBy(User::status, Collectors.counting()));
    }

    @Override
    public Optional<User> findById(final UserId id) {
        return Optional.ofNullable(this.users.get(id));
    }

    @Override
    public List<User> findAll(final Collection<UserId> ids) {
        return this.users.values().stream().filter(u -> ids.contains(u.id())).toList();
    }

    @Override
    public Optional<User> findByExternalIdentity(final ExternalIdentity identity) {
        return this.users.values().stream()
                .filter(u -> u.externalIdentity().equals(identity))
                .findFirst();
    }

    @Override
    public boolean existsRoot() {
        return this.users.values().stream().anyMatch(User::root);
    }

    @Override
    public User save(final User user) {
        final long actual =
                Optional.ofNullable(this.users.get(user.id())).map(User::version).orElse(0L);
        if (user.version() != actual) {
            throw new ConcurrentModificationException("User", user.id(), user.version(), actual);
        }
        final boolean isNew = !this.users.containsKey(user.id());
        final User stored =
                new User(
                        user.id(),
                        user.externalIdentity(),
                        user.email(),
                        user.displayName(),
                        user.status(),
                        user.root(),
                        user.claimRoles(),
                        user.manualRoles(),
                        user.firstSignIn(),
                        user.lastSignIn(),
                        isNew ? 0 : user.version() + 1);
        this.users.put(stored.id(), stored);
        return stored;
    }

    @Override
    public void delete(final User user) {
        final long actual =
                Optional.ofNullable(this.users.get(user.id())).map(User::version).orElse(-1L);
        if (user.version() != actual) {
            throw new ConcurrentModificationException("User", user.id(), user.version(), actual);
        }
        this.users.remove(user.id());
    }

    public int size() {
        return this.users.size();
    }
}
