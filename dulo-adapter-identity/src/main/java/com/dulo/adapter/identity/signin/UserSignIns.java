package com.dulo.adapter.identity.signin;

import com.dulo.adapter.identity.authserver.SignInAuthorizations;
import com.dulo.core.identity.port.out.SignInsPort;
import com.dulo.domain.user.UserId;

/**
 * Ends all sign-ins of a Dulo user, e.g. when an administrator deletes them: their browser sessions
 * and the authorizations their refresh tokens belong to. Both name the Dulo user id as principal.
 */
final class UserSignIns implements SignInsPort {

    private static final System.Logger LOG = System.getLogger(UserSignIns.class.getName());

    private final BrowserSessions browserSessions;
    private final SignInAuthorizations authorizations;

    UserSignIns(final BrowserSessions browserSessions, final SignInAuthorizations authorizations) {
        this.browserSessions = browserSessions;
        this.authorizations = authorizations;
    }

    @Override
    public void endAll(final UserId user) {
        final int sessions = this.browserSessions.invalidateSignedInAs(user.toString());
        final int signIns = this.authorizations.removeOf(user.toString());
        LOG.log(
                System.Logger.Level.INFO,
                "Ended the sign-ins of user {0}: {1} browser sessions and {2} authorizations",
                user,
                sessions,
                signIns);
    }
}
