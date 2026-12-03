package com.dulo.adapter.persistence.jpa.user;

import com.dulo.adapter.persistence.jpa.shared.Keyset;
import com.dulo.core.access.port.out.UserRepository;
import com.dulo.domain.access.AccessLevel;
import com.dulo.domain.access.Role;
import com.dulo.domain.shared.ConcurrentModificationException;
import com.dulo.domain.shared.PagePosition;
import com.dulo.domain.shared.SortOrder;
import com.dulo.domain.user.ExternalIdentity;
import com.dulo.domain.user.User;
import com.dulo.domain.user.UserId;
import com.dulo.domain.user.UserQuery;
import com.dulo.domain.user.UserSort;
import com.dulo.domain.user.UserStatus;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public class UserPersistenceAdapter implements UserRepository {

    /** Whether the user has one of the roles in {@code :%s}. */
    private static final String HAS_ROLE =
            "exists (select r from UserJpaEntity x join x.roles r"
                    + " where x.id = u.id and r.roleKey in :%s)";

    private final UserJpaRepository repository;
    private final EntityManager entityManager;

    UserPersistenceAdapter(final UserJpaRepository repository, final EntityManager entityManager) {
        this.repository = repository;
        this.entityManager = entityManager;
    }

    private static void checkVersion(final User user, final long actual) {
        if (user.version() != actual) {
            throw new ConcurrentModificationException("User", user.id(), user.version(), actual);
        }
    }

    private static Set<Role> roles(final UserJpaEntity entity, final String source) {
        return entity.getRoles().stream()
                .filter(assignment -> assignment.source().equals(source))
                // Only the built-in roles exist; changeset 0006 removed the others.
                .flatMap(assignment -> Role.fromKey(assignment.roleKey()).stream())
                .collect(Collectors.toSet());
    }

    private static Set<UserRoleAssignment> assignments(final User user) {
        final Set<UserRoleAssignment> assignments = new HashSet<>();
        user.claimRoles()
                .forEach(role ->
                        assignments.add(
                                new UserRoleAssignment(role.key(), UserRoleAssignment.CLAIM)));
        user.manualRoles()
                .forEach(role ->
                        assignments.add(
                                new UserRoleAssignment(role.key(), UserRoleAssignment.MANUAL)));
        return assignments;
    }

    private static User toDomain(final UserJpaEntity entity) {
        return new User(
                UserId.parse(entity.getId()),
                new ExternalIdentity(entity.getProviderId(), entity.getExternalSubject()),
                entity.getEmail(),
                entity.getDisplayName(),
                UserStatus.fromKey(entity.getStatus()).orElseThrow(),
                entity.isRoot(),
                roles(entity, UserRoleAssignment.CLAIM),
                roles(entity, UserRoleAssignment.MANUAL),
                entity.getFirstSignIn(),
                entity.getLastSignIn(),
                entity.getVersion());
    }

    /**
     * The query's conditions: only the filters that are set, so every database gets plain
     * conditions.
     */
    private static Keyset conditions(final UserQuery query) {
        final Keyset keyset = new Keyset();
        for (int i = 0; i < query.terms().size(); i++) {
            keyset.where(
                    "u.searchKey like :term%d%s".formatted(i, Keyset.escape()),
                    Map.of("term" + i, Keyset.containing(query.terms().get(i))));
        }
        final AccessLevel level = query.level();
        if (level == AccessLevel.NONE) {
            keyset.where("u.roles is empty", Map.of());
        } else if (level != null) {
            withHighestRole(keyset, level.role().orElseThrow());
        }
        final String providerId = query.providerId();
        if (providerId != null) {
            keyset.where("u.providerId = :providerId", Map.of("providerId", providerId));
        }
        final UserStatus status = query.status();
        if (status != null) {
            keyset.where("u.status = :status", Map.of("status", status.key()));
        }
        return keyset;
    }

    /** Only users who have the role and none above it. */
    private static void withHighestRole(final Keyset keyset, final Role role) {
        keyset.where(HAS_ROLE.formatted("level"), Map.of("level", List.of(role.key())));
        final List<String> higher =
                Arrays.stream(Role.values())
                        .filter(other -> other.compareTo(role) > 0)
                        .map(Role::key)
                        .toList();
        // "in" needs at least one value.
        if (!higher.isEmpty()) {
            keyset.where("not " + HAS_ROLE.formatted("higher"), Map.of("higher", higher));
        }
    }

    private static String sortColumn(final UserSort sort) {
        return switch (sort) {
            // Ids are UUIDv7, so sorting by id puts the oldest user first.
            case FIRST_SIGN_IN -> "u.id";
            case NAME -> "u.sortName";
            case LAST_SIGN_IN -> "u.lastSignIn";
        };
    }

    /** The value of the sort column for a sort key of the sort. */
    private static Object sortValue(final UserSort sort, final String key) {
        if (sort != UserSort.LAST_SIGN_IN) {
            return key;
        }
        try {
            return Instant.parse(key);
        } catch (final DateTimeParseException e) {
            throw new IllegalArgumentException(
                    "Invalid cursor; start again from the first page", e);
        }
    }

    @Override
    public List<User> find(
            final UserQuery query,
            final UserSort sort,
            final SortOrder order,
            final @Nullable PagePosition after,
            final int limit) {
        final String sortColumn = sortColumn(sort);
        final Keyset keyset =
                conditions(query)
                        .after(after, sortColumn, key -> sortValue(sort, key), "u.id", order);
        final TypedQuery<UserJpaEntity> jpql =
                this.entityManager.createQuery(
                        "select u from UserJpaEntity u"
                                + keyset.whereClause()
                                + Keyset.orderBy(sortColumn, "u.id", order),
                        UserJpaEntity.class);
        keyset.parameters().forEach(jpql::setParameter);
        return jpql.setMaxResults(limit).getResultList().stream()
                .map(UserPersistenceAdapter::toDomain)
                .toList();
    }

    @Override
    public Map<UserStatus, Long> countByStatus(final UserQuery query) {
        final Keyset keyset = conditions(query);
        final TypedQuery<Object[]> jpql =
                this.entityManager.createQuery(
                        "select u.status, count(u) from UserJpaEntity u"
                                + keyset.whereClause()
                                + " group by u.status",
                        Object[].class);
        keyset.parameters().forEach(jpql::setParameter);
        final Map<UserStatus, Long> counts = new EnumMap<>(UserStatus.class);
        jpql.getResultList()
                .forEach(row ->
                        counts.put(
                                UserStatus.fromKey((String) row[0]).orElseThrow(),
                                ((Number) row[1]).longValue()));
        return counts;
    }

    @Override
    public Optional<User> findById(final UserId id) {
        return this.repository.findById(id.toString()).map(UserPersistenceAdapter::toDomain);
    }

    @Override
    public Optional<User> findByExternalIdentity(final ExternalIdentity identity) {
        return this.repository
                .findByProviderIdAndExternalSubject(identity.providerId(), identity.subject())
                .map(UserPersistenceAdapter::toDomain);
    }

    @Override
    public boolean existsRoot() {
        return this.repository.existsByRootTrue();
    }

    @Override
    public User save(final User user) {
        final String id = user.id().toString();
        final UserJpaEntity entity =
                this.repository
                        .findById(id)
                        .map(existing -> {
                            checkVersion(user, existing.getVersion());
                            return existing;
                        })
                        .orElseGet(() -> {
                            checkVersion(user, 0L);
                            return new UserJpaEntity(id);
                        });

        entity.setProviderId(user.externalIdentity().providerId());
        entity.setExternalSubject(user.externalIdentity().subject());
        entity.setEmail(user.email());
        entity.setDisplayName(user.displayName());
        entity.setSortName(user.sortName());
        entity.setSearchKey(user.searchKey());
        entity.setStatus(user.status().key());
        entity.setRoot(user.root());
        entity.setRoles(assignments(user));
        entity.setFirstSignIn(user.firstSignIn());
        entity.setLastSignIn(user.lastSignIn());
        return toDomain(this.repository.saveAndFlush(entity));
    }

    @Override
    public void delete(final User user) {
        final UserJpaEntity entity =
                this.repository
                        .findById(user.id().toString())
                        .orElseThrow(() ->
                                new ConcurrentModificationException(
                                        "User", user.id(), user.version(), -1));
        checkVersion(user, entity.getVersion());
        this.repository.delete(entity);
        this.repository.flush();
    }
}
