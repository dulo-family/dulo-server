package com.dulo.core.identity.port.out;

import com.dulo.domain.user.UserId;

/** The sign-ins the identity adapter keeps: browser sessions and authorizations. */
public interface SignInsPort {

    /**
     * Ends all of a user's sign-ins: their browser sessions end, so the next authorization request
     * goes to the identity provider again, and their authorizations are removed, so their refresh
     * tokens stop working. Access tokens already issued stay valid until they expire.
     */
    void endAll(UserId user);
}
