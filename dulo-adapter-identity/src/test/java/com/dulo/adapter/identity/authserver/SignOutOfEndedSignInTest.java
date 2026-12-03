package com.dulo.adapter.identity.authserver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.dulo.adapter.identity.settings.TestSettings;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Signing out of a sign-in that is already gone. */
class SignOutOfEndedSignInTest {

    private static final String ISSUER = "https://tree.example.com";
    private static final String USER = "0193a0c4-0000-7000-8000-000000000001";

    /** Treats {@code dulo:<subject>} as an ID token Dulo issued for that subject. */
    private static final JwtDecoder ID_TOKENS =
            token -> {
                if (!token.startsWith("dulo:")) {
                    throw new BadJwtException("Not a Dulo ID token");
                }
                return Jwt.withTokenValue(token)
                        .header("alg", "RS256")
                        .subject(token.substring("dulo:".length()))
                        .build();
            };

    private final SignInAuthorizations authorizations = new SignInAuthorizations();
    private final SignOutOfEndedSignIn handler =
            new SignOutOfEndedSignIn(this.authorizations, ID_TOKENS, TestSettings.SIGN_IN_URL);
    private final MockHttpSession session = new MockHttpSession();

    private static OAuth2AuthenticationException error(final String code) {
        return new OAuth2AuthenticationException(
                new OAuth2Error(code, "OpenID Connect 1.0 Logout Request Parameter: x", null));
    }

    private static String sign(
            final JWKSource<SecurityContext> keys,
            final String audience,
            final Instant issuedAt,
            final Instant expiresAt) {
        final JwtClaimsSet claims =
                JwtClaimsSet.builder()
                        .issuer(ISSUER)
                        .subject(USER)
                        .audience(List.of(audience))
                        .issuedAt(issuedAt)
                        .expiresAt(expiresAt)
                        .build();
        return new NimbusJwtEncoder(keys)
                .encode(
                        JwtEncoderParameters.from(
                                JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
                .getTokenValue();
    }

    private static JWKSource<SecurityContext> newKeys() throws Exception {
        final RSAKey key = new RSAKeyGenerator(2048).keyID("k").generate();
        return new ImmutableJWKSet<>(new JWKSet(key));
    }

    @AfterEach
    void clearSignedInUser() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void endedSignInOfTheSessionUserEndsTheSessionAndGoesToTheSignInPage() throws Exception {
        this.signedIn(USER);

        final MockHttpServletResponse response =
                this.signOut("dulo:" + USER, error(OAuth2ErrorCodes.INVALID_TOKEN));

        assertThat(response.getRedirectedUrl()).isEqualTo(TestSettings.SIGN_IN_URL.toString());
        assertThat(this.session.isInvalid()).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void hintsOfSomeoneElseOnlyGoToTheSignInPage() throws Exception {
        this.signedIn(USER);

        for (final String hint : List.of("dulo:someone-else", "forged")) {
            final MockHttpServletResponse response =
                    this.signOut(hint, error(OAuth2ErrorCodes.INVALID_TOKEN));

            assertThat(response.getRedirectedUrl())
                    .as(hint)
                    .isEqualTo(TestSettings.SIGN_IN_URL.toString());
            assertThat(this.session.isInvalid()).as(hint).isFalse();
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        }
    }

    @Test
    void withoutASessionItGoesToTheSignInPage() throws Exception {
        final MockHttpServletResponse response =
                this.signOut("dulo:" + USER, error(OAuth2ErrorCodes.INVALID_TOKEN));

        assertThat(response.getRedirectedUrl()).isEqualTo(TestSettings.SIGN_IN_URL.toString());
    }

    @Test
    void otherErrorsKeepSpringsAnswer() throws Exception {
        this.signedIn(USER);
        // A sign-in that still exists: the hint was rejected for another reason, such as sid.
        final RegisteredClient web =
                Objects.requireNonNull(
                        new AuthorizationServerConfiguration()
                                .registeredClientRepository(TestSettings.settings())
                                .findByClientId("dulo-web"));
        this.authorizations.save(
                OAuth2Authorization.withRegisteredClient(web)
                        .principalName(USER)
                        .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                        .token(
                                new OidcIdToken(
                                        "dulo:" + USER,
                                        Instant.now(),
                                        Instant.now().plusSeconds(60),
                                        Map.of("sub", USER)))
                        .build());

        final MockHttpServletResponse known =
                this.signOut("dulo:" + USER, error(OAuth2ErrorCodes.INVALID_TOKEN));
        final MockHttpServletResponse badRequest =
                this.signOut("dulo:other", error(OAuth2ErrorCodes.INVALID_REQUEST));
        final MockHttpServletResponse noHint =
                this.signOut(null, error(OAuth2ErrorCodes.INVALID_REQUEST));

        for (final MockHttpServletResponse response : List.of(known, badRequest, noHint)) {
            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(response.getErrorMessage()).contains("Logout Request Parameter");
            assertThat(response.getRedirectedUrl()).isNull();
        }
        assertThat(this.session.isInvalid()).isFalse();
    }

    @Test
    void idTokensMustBeDulosForTheClientButMayHaveExpired() throws Exception {
        final JWKSource<SecurityContext> keys = newKeys();
        final JwtDecoder decoder = SignOutOfEndedSignIn.idTokens(keys, ISSUER, "dulo-web");
        final Instant longAgo = Instant.parse("2025-01-01T00:00:00Z");

        assertThat(decoder.decode(sign(keys, "dulo-web", longAgo, longAgo.plusSeconds(1800))))
                .extracting(Jwt::getSubject)
                .isEqualTo(USER);
        final Instant now = Instant.now();
        assertThatThrownBy(() -> decoder.decode(sign(keys, ISSUER, now, now.plusSeconds(60))))
                .as("an access token's audience")
                .isInstanceOf(JwtException.class);
        assertThatThrownBy(
                        () -> decoder.decode(sign(newKeys(), "dulo-web", now, now.plusSeconds(60))))
                .as("another key")
                .isInstanceOf(JwtException.class);
    }

    private void signedIn(final String userId) {
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken(userId, null, "ROLE_USER"));
    }

    private MockHttpServletResponse signOut(
            final @Nullable String hint, final OAuth2AuthenticationException error)
            throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/connect/logout");
        request.setSession(this.session);
        if (hint != null) {
            request.setParameter("id_token_hint", hint);
        }
        request.setParameter("post_logout_redirect_uri", "https://elsewhere.example.com/");
        final MockHttpServletResponse response = new MockHttpServletResponse();
        this.handler.onAuthenticationFailure(request, response, error);
        return response;
    }
}
