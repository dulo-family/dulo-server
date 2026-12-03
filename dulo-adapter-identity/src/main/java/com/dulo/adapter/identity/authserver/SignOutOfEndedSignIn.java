package com.dulo.adapter.identity.authserver;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.jwt.JwtAudienceValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;

import java.io.IOException;
import java.net.URI;
import java.util.Optional;

/**
 * Finishes a sign-out whose sign-in is already gone. The end-session endpoint ({@code
 * /connect/logout}) rejects an {@code id_token_hint} it has no authorization for, which happens
 * after a restart (authorizations live in memory) or when another tab already signed out. Spring
 * answers that with a 400, which the browser shows, since the web client leaves the app to sign
 * out. Here the sign-out counts as done instead, and the browser goes to the sign-in page.
 *
 * <p>It never redirects to the request's {@code post_logout_redirect_uri}: without the
 * authorization there is no client to check it against. It ends the browser's session only when the
 * hint is an ID token that Dulo issued to the web client for the user of that session, as a
 * successful sign-out would; anything else, which another site could make a browser send, only
 * redirects. Other sign-out errors keep Spring's answer.
 */
final class SignOutOfEndedSignIn implements AuthenticationFailureHandler {

    private static final String ID_TOKEN_HINT = "id_token_hint";
    private static final OAuth2TokenType ID_TOKEN =
            new OAuth2TokenType(OidcParameterNames.ID_TOKEN);

    private final OAuth2AuthorizationService authorizations;
    private final JwtDecoder idTokens;
    private final URI signInUrl;
    private final SecurityContextLogoutHandler endSession = new SecurityContextLogoutHandler();
    private final RedirectStrategy redirect = new DefaultRedirectStrategy();

    /**
     * @param idTokens checks that an {@code id_token_hint} is an ID token Dulo issued to the web
     *     client, see {@link #idTokens(JWKSource, String, String)}
     */
    SignOutOfEndedSignIn(
            final OAuth2AuthorizationService authorizations,
            final JwtDecoder idTokens,
            final URI signInUrl) {
        this.authorizations = authorizations;
        this.idTokens = idTokens;
        this.signInUrl = signInUrl;
    }

    /**
     * Checks the ID tokens Dulo issued to a client: signed with Dulo's key, by this issuer, for
     * that client. Expired ones pass, as they do at the end-session endpoint.
     */
    static JwtDecoder idTokens(
            final JWKSource<SecurityContext> jwkSource,
            final String issuer,
            final String clientId) {
        final NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSource(jwkSource).build();
        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        new JwtIssuerValidator(issuer), new JwtAudienceValidator(clientId)));
        return decoder;
    }

    private static boolean isInvalidToken(final AuthenticationException exception) {
        return exception instanceof final OAuth2AuthenticationException e
                && OAuth2ErrorCodes.INVALID_TOKEN.equals(e.getError().getErrorCode());
    }

    /** Spring's answer: a 400 with the OAuth2 error. */
    private static void reject(
            final HttpServletResponse response, final AuthenticationException exception)
            throws IOException {
        final String error =
                exception instanceof final OAuth2AuthenticationException e
                        ? e.getError().toString()
                        : String.valueOf(exception.getMessage());
        response.sendError(HttpStatus.BAD_REQUEST.value(), error);
    }

    @Override
    public void onAuthenticationFailure(
            final HttpServletRequest request,
            final HttpServletResponse response,
            final AuthenticationException exception)
            throws IOException {
        final String hint = request.getParameter(ID_TOKEN_HINT);
        if (hint == null || !isInvalidToken(exception) || this.isKnown(hint)) {
            reject(response, exception);
            return;
        }
        final Authentication session = SecurityContextHolder.getContext().getAuthentication();
        if (session != null && this.subject(hint).filter(session.getName()::equals).isPresent()) {
            this.endSession.logout(request, response, session);
        }
        this.redirect.sendRedirect(request, response, this.signInUrl.toString());
    }

    private boolean isKnown(final String hint) {
        return this.authorizations.findByToken(hint, ID_TOKEN) != null;
    }

    /** The Dulo user id an ID token Dulo issued names, if the hint is one. */
    private Optional<String> subject(final String hint) {
        try {
            return Optional.ofNullable(this.idTokens.decode(hint).getSubject());
        } catch (final JwtException e) {
            return Optional.empty();
        }
    }
}
