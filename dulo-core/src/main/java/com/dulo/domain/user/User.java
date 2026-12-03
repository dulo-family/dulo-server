package com.dulo.domain.user;

import com.dulo.domain.access.AccessLevel;
import com.dulo.domain.access.Role;
import com.dulo.domain.shared.SearchText;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A person who signs in to Dulo through an identity provider.
 *
 * @param email the email address the provider reported at the last sign-in
 * @param displayName the name the provider reported at the last sign-in
 * @param root true for the user who completed the initial setup; bypasses all permission checks
 * @param claimRoles roles derived from the provider's claims, recomputed at every sign-in
 * @param manualRoles roles an administrator assigned
 * @param firstSignIn when the user first signed in, which is when they became a user; null for
 *     users from before the change history, whose first sign-in is unknown
 * @param lastSignIn when the user last signed in
 * @param version optimistic-locking version, 0 for a user that has not been stored yet
 */
public record User(
        UserId id,
        ExternalIdentity externalIdentity,
        @Nullable String email,
        @Nullable String displayName,
        UserStatus status,
        boolean root,
        Set<Role> claimRoles,
        Set<Role> manualRoles,
        @Nullable Instant firstSignIn,
        Instant lastSignIn,
        long version) {

    public static final int EMAIL_MAX_LENGTH = 320;
    public static final int DISPLAY_NAME_MAX_LENGTH = 200;

    public User {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(externalIdentity, "externalIdentity");
        email = clean(email, EMAIL_MAX_LENGTH);
        displayName = clean(displayName, DISPLAY_NAME_MAX_LENGTH);
        Objects.requireNonNull(status, "status");
        claimRoles = Set.copyOf(claimRoles);
        manualRoles = Set.copyOf(manualRoles);
        Objects.requireNonNull(lastSignIn, "lastSignIn");
        if (root && status != UserStatus.ACTIVE) {
            throw new IllegalArgumentException("The root user must be active");
        }
        if (version < 0) {
            throw new IllegalArgumentException("version must not be negative");
        }
    }

    /** A user signing in for the first time. */
    public static User register(
            final ExternalIdentity externalIdentity,
            final @Nullable String email,
            final @Nullable String displayName,
            final UserStatus status,
            final Set<Role> claimRoles,
            final Instant signedInAt) {
        return new User(
                UserId.newId(),
                externalIdentity,
                email,
                displayName,
                status,
                false,
                claimRoles,
                Set.of(),
                signedInAt,
                signedInAt,
                0);
    }

    /**
     * The text users are sorted by name with: the display name, or the email without one, made
     * {@link SearchText#sortable sortable}; empty without either.
     */
    public static String sortName(
            final @Nullable String displayName, final @Nullable String email) {
        return Optional.ofNullable(displayName)
                .or(() -> Optional.ofNullable(email))
                .map(SearchText::sortable)
                .orElse("");
    }

    /**
     * Blank values become null; longer values are cut, since they come from the provider and must
     * not block the sign-in.
     */
    private static @Nullable String clean(final @Nullable String value, final int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        final String stripped = value.strip();
        return stripped.length() > maxLength ? stripped.substring(0, maxLength) : stripped;
    }

    /** All roles of the user: from claims and assigned by hand. */
    public Set<Role> roles() {
        final Set<Role> roles = new HashSet<>(claimRoles);
        roles.addAll(manualRoles);
        return Set.copyOf(roles);
    }

    /** The highest of the user's roles. */
    public AccessLevel level() {
        return AccessLevel.of(this.roles());
    }

    /** See {@link #sortName(String, String)}. */
    public String sortName() {
        return sortName(displayName, email);
    }

    /** The display name and the email, folded for searching: see {@link SearchText#key}. */
    public String searchKey() {
        return SearchText.key(displayName, email);
    }

    /** The user after another sign-in, with the provider's current profile and claim roles. */
    public User signedIn(
            final @Nullable String email,
            final @Nullable String displayName,
            final Set<Role> claimRoles,
            final Instant signedInAt) {
        return new User(
                id,
                externalIdentity,
                email,
                displayName,
                status,
                root,
                claimRoles,
                manualRoles,
                firstSignIn,
                signedInAt,
                version);
    }

    public User withStatus(final UserStatus status) {
        return new User(
                id,
                externalIdentity,
                email,
                displayName,
                status,
                root,
                claimRoles,
                manualRoles,
                firstSignIn,
                lastSignIn,
                version);
    }

    public User withManualRoles(final Set<Role> manualRoles) {
        return new User(
                id,
                externalIdentity,
                email,
                displayName,
                status,
                root,
                claimRoles,
                manualRoles,
                firstSignIn,
                lastSignIn,
                version);
    }

    /** The user as root: active and exempt from permission checks. */
    public User asRoot() {
        return new User(
                id,
                externalIdentity,
                email,
                displayName,
                UserStatus.ACTIVE,
                true,
                claimRoles,
                manualRoles,
                firstSignIn,
                lastSignIn,
                version);
    }
}
