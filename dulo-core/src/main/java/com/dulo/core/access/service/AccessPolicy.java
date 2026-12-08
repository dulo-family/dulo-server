package com.dulo.core.access.service;

import com.dulo.core.access.port.out.UserRepository;
import com.dulo.core.tree.port.out.FeatureOverridesPort;
import com.dulo.core.tree.port.out.TreeSettingsRepository;
import com.dulo.domain.access.Access;
import com.dulo.domain.access.AccessDeniedException;
import com.dulo.domain.access.AccessDeniedException.Reason;
import com.dulo.domain.access.Permissions;
import com.dulo.domain.access.Role;
import com.dulo.domain.feature.Feature;
import com.dulo.domain.feature.FeatureOverrides;
import com.dulo.domain.tree.TreeSettings;
import com.dulo.domain.user.Actor;
import com.dulo.domain.user.User;
import com.dulo.domain.user.UserId;
import com.dulo.domain.user.UserStatus;

import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Decides whether a user may perform an operation. Every use case calls it, so all APIs share the
 * same rules. Users are read from the database on every call, so changes to their roles take effect
 * immediately. Call it inside the use case's unit of work.
 */
public class AccessPolicy {

    private final UserRepository users;
    private final TreeSettingsRepository trees;
    private final FeatureOverridesPort featureOverrides;

    public AccessPolicy(
            final UserRepository users,
            final TreeSettingsRepository trees,
            final FeatureOverridesPort featureOverrides) {
        this.users = users;
        this.trees = trees;
        this.featureOverrides = featureOverrides;
    }

    private static boolean isEnabled(
            final @Nullable TreeSettings tree,
            final FeatureOverrides overrides,
            final Feature feature) {
        return Optional.ofNullable(tree)
                .map(settings -> settings.isEnabled(feature, overrides))
                // Before the initial setup only forced and always-on features are enabled.
                .orElseGet(() ->
                        !feature.toggleable() || overrides.forcedState(feature).orElse(false));
    }

    private static Permissions rolePermissions(final User user) {
        return Role.permissionsOf(user.roles());
    }

    /**
     * Checks that the user is active, the feature is enabled, and the user is root or one of their
     * roles grants the access.
     *
     * @return the user with their resolved permissions
     * @throws AccessDeniedException if any check fails
     */
    public Actor require(final UserId userId, final Feature feature, final Access access) {
        return this.grant(userId, feature, access).actor();
    }

    /**
     * Checks like {@link #require}, and also finds every feature the user may view, for the
     * summaries of related records. Reads the tree once.
     *
     * @throws AccessDeniedException if any check fails
     */
    public Grant grant(final UserId userId, final Feature feature, final Access access) {
        final Actor actor = this.requireActive(userId);
        final TreeSettings tree = this.trees.find().orElse(null);
        final FeatureOverrides overrides = this.featureOverrides.overrides();
        if (!isEnabled(tree, overrides, feature)) {
            throw new AccessDeniedException(
                    Reason.FEATURE_DISABLED,
                    "The feature '%s' is disabled".formatted(feature.key()));
        }
        if (!actor.root() && !actor.permissions().allows(feature, access)) {
            throw new AccessDeniedException(
                    Reason.NOT_PERMITTED,
                    "Your roles do not allow %s access to '%s'"
                            .formatted(access.key(), feature.key()));
        }
        final Set<Feature> viewable = EnumSet.noneOf(Feature.class);
        for (final Feature each : Feature.values()) {
            if (isEnabled(tree, overrides, each)
                    && (actor.root() || actor.permissions().allows(each, Access.VIEW))) {
                viewable.add(each);
            }
        }
        return new Grant(actor, viewable);
    }

    /**
     * Checks only that the user exists and is active.
     *
     * @return the user with their resolved permissions
     * @throws AccessDeniedException if the user is unknown, pending or disabled
     */
    public Actor requireActive(final UserId userId) {
        final User user =
                this.users
                        .findById(userId)
                        .orElseThrow(() ->
                                new AccessDeniedException(
                                        Reason.UNKNOWN_USER, "The user does not exist"));
        switch (user.status()) {
            case PENDING ->
                    throw new AccessDeniedException(
                            Reason.ACCOUNT_PENDING,
                            "Your account is waiting for an administrator's approval");
            case DISABLED ->
                    throw new AccessDeniedException(
                            Reason.ACCOUNT_DISABLED, "Your account is disabled");
            case ACTIVE -> {
                // Allowed; the permissions decide the rest.
            }
        }
        if (user.root()) {
            return new Actor(user.id(), true, Permissions.all());
        }
        return new Actor(user.id(), false, rolePermissions(user));
    }

    /**
     * What the user may do right now: nothing unless they are active, everything on enabled
     * features for root, and otherwise their roles' permissions on enabled features.
     */
    public Permissions effectivePermissions(final User user) {
        if (user.status() != UserStatus.ACTIVE) {
            return Permissions.none();
        }
        final Permissions granted = user.root() ? Permissions.all() : rolePermissions(user);
        final Map<Feature, Set<Access>> enabled = new EnumMap<>(Feature.class);
        granted.grants()
                .forEach((feature, access) -> {
                    if (this.isEnabled(feature)) {
                        enabled.put(feature, access);
                    }
                });
        return new Permissions(enabled);
    }

    private boolean isEnabled(final Feature feature) {
        return isEnabled(
                this.trees.find().orElse(null), this.featureOverrides.overrides(), feature);
    }
}
