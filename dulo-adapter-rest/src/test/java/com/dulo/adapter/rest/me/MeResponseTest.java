package com.dulo.adapter.rest.me;

import static org.assertj.core.api.Assertions.assertThat;

import com.dulo.core.access.port.in.CurrentUserView;
import com.dulo.domain.access.Permissions;
import com.dulo.domain.access.Role;
import com.dulo.domain.user.ExternalIdentity;
import com.dulo.domain.user.User;
import com.dulo.domain.user.UserId;
import com.dulo.domain.user.UserStatus;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;

class MeResponseTest {

    private static final Instant LAST_SIGN_IN = Instant.parse("2026-12-04T10:15:30Z");

    private static User user(final Instant firstSignIn) {
        return User.register(
                        new ExternalIdentity("google", "subject"),
                        "ada@example.com",
                        "Ada",
                        UserStatus.ACTIVE,
                        Set.of(Role.VIEWER),
                        firstSignIn)
                .withManualRoles(Set.of(Role.EDITOR, Role.CONTRIBUTOR))
                .signedIn("ada@example.com", "Ada", Set.of(Role.VIEWER), LAST_SIGN_IN);
    }

    @Test
    void showsWhereTheRolesComeFromAndWhenTheUserSignedIn() {
        final Instant firstSignIn = Instant.parse("2026-11-20T08:00:00Z");
        final User user = user(firstSignIn);

        final MeResponse me = MeResponse.from(new CurrentUserView(user, Permissions.none()));

        assertThat(me.id()).isEqualTo(user.id().toString());
        assertThat(me.provider()).isEqualTo("google");
        assertThat(me.status()).isEqualTo("active");
        assertThat(me.roles()).containsExactly("contributor", "editor", "viewer");
        assertThat(me.claimRoles()).containsExactly("viewer");
        assertThat(me.manualRoles()).containsExactly("contributor", "editor");
        assertThat(me.firstSignIn()).isEqualTo(firstSignIn);
        assertThat(me.lastSignIn()).isEqualTo(LAST_SIGN_IN);
    }

    @Test
    void theFirstSignInOfUsersFromBeforeTheChangeHistoryIsUnknown() {
        final User registered = user(LAST_SIGN_IN);
        final User old =
                new User(
                        UserId.newId(),
                        registered.externalIdentity(),
                        registered.email(),
                        registered.displayName(),
                        registered.status(),
                        registered.root(),
                        registered.claimRoles(),
                        registered.manualRoles(),
                        null,
                        registered.lastSignIn(),
                        registered.version());

        final MeResponse me = MeResponse.from(new CurrentUserView(old, Permissions.none()));

        assertThat(me.firstSignIn()).isNull();
        assertThat(me.lastSignIn()).isEqualTo(LAST_SIGN_IN);
    }
}
