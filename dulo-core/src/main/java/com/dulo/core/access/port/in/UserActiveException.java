package com.dulo.core.access.port.in;

import com.dulo.domain.user.UserId;

/** Active users can't be deleted: an administrator disables them first. */
public class UserActiveException extends RuntimeException {

    public UserActiveException(final UserId id) {
        super("The user '%s' is active. Disable them before deleting them.".formatted(id));
    }
}
