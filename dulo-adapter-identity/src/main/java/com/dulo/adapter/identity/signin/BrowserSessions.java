package com.dulo.adapter.identity.signin;

import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionEvent;
import jakarta.servlet.http.HttpSessionIdListener;
import jakarta.servlet.http.HttpSessionListener;

import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The open browser sessions by id, so a back-channel logout, which comes from the identity provider
 * and not from the browser, can end one, and deleting a user can end theirs. Registered with the
 * servlet container as a listener.
 */
final class BrowserSessions implements HttpSessionListener, HttpSessionIdListener {

    private final Map<String, HttpSession> sessions = new ConcurrentHashMap<>();

    /** The principal name of the session's sign-in, or null when nobody signed in with it. */
    private static @Nullable String signedInAs(final HttpSession session) {
        try {
            return session.getAttribute(
                                    HttpSessionSecurityContextRepository
                                            .SPRING_SECURITY_CONTEXT_KEY)
                            instanceof final SecurityContext context
                    ? Optional.ofNullable(context.getAuthentication())
                            .map(Authentication::getName)
                            .orElse(null)
                    : null;
        } catch (final IllegalStateException _) {
            // It ended in the meantime.
            return null;
        }
    }

    @Override
    public void sessionCreated(final HttpSessionEvent event) {
        this.sessions.put(event.getSession().getId(), event.getSession());
    }

    @Override
    public void sessionDestroyed(final HttpSessionEvent event) {
        this.sessions.remove(event.getSession().getId());
    }

    @Override
    public void sessionIdChanged(final HttpSessionEvent event, final String oldSessionId) {
        this.sessions.remove(oldSessionId);
        this.sessions.put(event.getSession().getId(), event.getSession());
    }

    /** Ends the session with the given id, if it's still open. */
    void invalidate(final String sessionId) {
        Optional.ofNullable(this.sessions.remove(sessionId))
                .ifPresent(session -> {
                    try {
                        session.invalidate();
                    } catch (final IllegalStateException _) {
                        // It ended in the meantime.
                    }
                });
    }

    /**
     * Ends the sessions signed in as the given principal.
     *
     * @param principalName the Dulo user id, the sign-in's principal name
     * @return how many were ended
     */
    int invalidateSignedInAs(final String principalName) {
        int ended = 0;
        for (final String id : this.sessions.keySet()) {
            final HttpSession session = this.sessions.get(id);
            if (session != null && principalName.equals(signedInAs(session))) {
                this.invalidate(id);
                ended++;
            }
        }
        return ended;
    }
}
