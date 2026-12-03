package com.dulo.domain.access;

import com.dulo.domain.feature.Feature;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The built-in roles. They are access levels, from the fewest permissions to the most: each allows
 * everything the one before it does. A user's level is the highest of their roles.
 */
public enum Role {
    VIEWER("Viewer", permissions(EnumSet.of(Access.VIEW), false)),
    CONTRIBUTOR(
            "Contributor", permissions(EnumSet.of(Access.VIEW, Access.CREATE, Access.EDIT), false)),
    EDITOR("Editor", permissions(EnumSet.allOf(Access.class), true)),
    ADMIN("Administrator", Permissions.all()),
    ;

    private final String displayName;
    private final Permissions permissions;

    Role(final String displayName, final Permissions permissions) {
        this.displayName = displayName;
        this.permissions = permissions;
    }

    /** The role with the given {@link #key()}, ignoring case. */
    public static Optional<Role> fromKey(final String key) {
        return Arrays.stream(values()).filter(r -> r.key().equalsIgnoreCase(key)).findFirst();
    }

    /** The highest of the roles, empty when there are none. */
    public static Optional<Role> highest(final Collection<Role> roles) {
        return roles.stream().max(Comparator.naturalOrder());
    }

    /**
     * What a user with the roles may do: what the highest of them allows, nothing without roles.
     */
    public static Permissions permissionsOf(final Collection<Role> roles) {
        return highest(roles).map(Role::permissions).orElse(Permissions.none());
    }

    /**
     * Genealogy records get the given access; views over them only view access; the audit log view
     * access when asked for.
     */
    private static Permissions permissions(final Set<Access> onRecords, final boolean auditLog) {
        final Map<Feature, Set<Access>> grants = new EnumMap<>(Feature.class);
        EnumSet.of(Feature.PEOPLE, Feature.FAMILIES, Feature.EVENTS, Feature.PLACES)
                .forEach(f -> grants.put(f, onRecords));
        EnumSet.of(Feature.TREE_VIEW, Feature.MAP_VIEW, Feature.TIMELINE)
                .forEach(f -> grants.put(f, Set.of(Access.VIEW)));
        if (auditLog) {
            grants.put(Feature.AUDIT_LOG, Set.of(Access.VIEW));
        }
        return new Permissions(grants);
    }

    /** Stable external name, e.g. {@code editor}, used in the configuration and the API. */
    public String key() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    /** English name, e.g. {@code Administrator}. Clients translate the key instead. */
    public String displayName() {
        return this.displayName;
    }

    public Permissions permissions() {
        return this.permissions;
    }

    /** The {@link #key()}, so the configuration schema lists the keys. */
    @Override
    public String toString() {
        return this.key();
    }
}
