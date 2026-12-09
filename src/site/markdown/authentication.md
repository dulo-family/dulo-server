# Authentication

Dulo does not store passwords. Users sign in with an identity provider you already use, such as
Google, Microsoft or a self-hosted one like Pocket ID. Dulo then issues its own tokens to its own
clients.

## The server's three roles

1. **A client of the identity providers.** Dulo has its own client ID, and usually a secret, at
   each provider in `dulo.identity.providers`. It signs users in with the OpenID Connect
   authorization code flow, always with PKCE (`S256`), so a provider may require PKCE for Dulo's
   client (in Pocket ID, the client's **PKCE** option). On the first sign-in it creates a Dulo
   user, and on every sign-in it maps the provider's roles claim to Dulo roles.
2. **An authorization server** for Dulo's clients: the web client, tools like Postman, and later
   MCP clients. It issues JWT access tokens whose subject (`sub`) is the Dulo user id.
   - Access tokens last 15 minutes. They are JWT access tokens as
     [RFC 9068](https://www.rfc-editor.org/rfc/rfc9068) defines them: type `at+jwt`, a
     `client_id` claim, and Dulo's own URL as the audience (`aud`).
   - Refresh tokens last 30 days and are replaced on every use.
   - Signing out, in Dulo or at the identity provider, makes the refresh token stop working
     (see [Signing out](#signing-out)).
   - Authorizations and refresh tokens are kept in memory, so after a restart users sign in again.
     If the provider's session is still alive, that needs no password.
3. **A resource server.** Every API call needs one of Dulo's access tokens. Dulo checks the token
   with its own key, without calling the provider, and accepts only access tokens: an ID token
   from the same sign-in has the same user and signature, but is rejected with 401. What the user may do comes from Dulo's
   database, not from the token, so a role change takes effect on the next call.

The key that signs the tokens is created on the first start and stored in the database. It is
published at `/oauth2/jwks`.

## Sign-in flow

<pre class="mermaid">
sequenceDiagram
    autonumber
    actor B as Browser (web client)
    participant AS as Dulo authorization server
    participant IdP as Identity provider
    participant API as Dulo API (resource server)
    B->>AS: GET /oauth2/authorize?client_id=dulo-web&code_challenge=…
    AS-->>B: 302 to the web client's sign-in page (no Dulo session yet)
    B->>API: GET /api/v1/identity-providers
    B->>AS: GET /oauth2/authorization/{providerId} (the user picks a provider)
    AS-->>B: 302 to the provider's authorize endpoint (Dulo's client ID there)
    B->>IdP: The user signs in
    IdP-->>B: 302 /login/oauth2/code/{providerId}?code=…
    B->>AS: Follows the redirect
    AS->>IdP: POST token endpoint (code + Dulo's client secret)
    IdP-->>AS: ID token (sub, email, name, groups)
    AS->>AS: Finds or creates the Dulo user, maps claims to roles
    AS-->>B: 302 back to /oauth2/authorize, now with a Dulo session
    AS-->>B: 302 redirect_uri?code=…
    B->>AS: POST /oauth2/token (code + code_verifier)
    AS-->>B: Access token (JWT, sub = Dulo user id, 15 min) + refresh token
    B->>API: GET /api/v1/tree, Authorization: Bearer …
    API->>API: Checks the JWT with Dulo's key, then the user's status, roles and features
    API-->>B: 200, or a 401/403 problem
</pre>

The server skips the web client's sign-in page (step 2) when the choice is clear: only one
provider is configured, or the authorization request names one with `idp=<providerId>`.

The web client is the public client `dulo-web`. By default it runs under the public URL, as in the
Docker image: its sign-in page is `<public-url>/sign-in` and its redirect URI
`<public-url>/auth/callback`. A web client served elsewhere needs `dulo.clients.web.redirect-uris`,
`allowed-origins` and `sign-in-url`; `deploy/dev/dulo.dev.yaml` shows them for local development.

## Signing out

- **In Dulo:** the web client signs out at the end-session endpoint (`/connect/logout`). That
  ends the browser's Dulo session and removes that sign-in's authorization, so its refresh token
  stops working. The user stays signed in at the identity provider.
- **When the sign-in is already gone:** after a restart (authorizations are kept in memory), or
  when another tab already signed out, the end-session endpoint knows no authorization for the ID
  token. Dulo then counts the sign-out as done and redirects to the web client's sign-in page,
  never to the requested `post_logout_redirect_uri`, which it can't check. It ends the browser's
  session only when the ID token is one Dulo issued to the web client for that session's user, so
  another site can't sign a browser out. Other end-session errors answer `400`.
- **At the identity provider:** providers that support
  [OpenID Connect Back-Channel Logout](https://openid.net/specs/openid-connect-backchannel-1_0.html)
  tell Dulo when a user signs out there, or when an administrator ends their sessions. Register
  `<public-url>/logout/connect/back-channel/<providerId>` as the provider's back-channel logout
  URL, e.g. `https://dulo.example.com/logout/connect/back-channel/pocketid`. Dulo checks the
  logout token with the provider's keys, then ends the browser sessions of that sign-in and
  removes the authorizations that came from it. A logout token with `sid` ends that provider
  session only; one with just `sub` ends all of the user's sign-ins with that provider.
- Either way, access tokens already issued stay valid until they expire (at most 15 minutes).

## Users and roles

- New users are **active** when `dulo.registration.mode` is `auto`, or when a role mapping matches
  their claims. Otherwise they are **pending** until an administrator approves them.
- A pending user becomes active as soon as a later sign-in matches a role mapping.
- Dulo has four built-in roles, which are access levels. Each allows everything the one before it
  does:

  | Role          | May                                                                   |
  |---------------|-----------------------------------------------------------------------|
  | `viewer`      | see the people, families, events and places, and the views over them. |
  | `contributor` | also add and change records.                                          |
  | `editor`      | also delete records, and read the audit history.                      |
  | `admin`       | do everything, including the administration of users and the tree.   |

  There are no other roles. A user's level is the highest of their roles.
- `role-mappings` maps each value of the provider's roles claim to one of these roles, e.g.
  `dulo-admins: admin`, and `default-role` names one too. Any other value, or a list of roles per
  claim value, stops the server at startup.
- A user's roles are the roles mapped from the provider's claims, which are recomputed at every
  sign-in, plus the roles an administrator assigns. Users whose claims match no mapping get the
  provider's `default-role`. The provider's roles are the minimum: an administrator can raise a
  user's level by hand, but not lower it below what the provider gives.
- Google sends no group claims, so Google users depend on the default role and on roles assigned
  by hand.
- `GET /api/v1/admin/users` lists the users a page at a time: `limit` (1 to 200, 50 by default)
  and `after`, the `next` cursor of the previous page. The answer is
  `{ items, next, counts, total }`; `total` is how many users match every filter, the status too.
  - `sort`: `first-sign-in` (the default), `name` (the display name, or the email without one) or
    `last-sign-in`. Users with the same value follow in the order they first signed in.
  - `order`: `asc` (the default: A to Z, oldest first) or `desc`. A `next` cursor only works with
    the sort and order it came from.

  Its other parameters narrow the list, and an empty one doesn't filter:
  - `q`: words that the display name or the email must all contain, ignoring case and accents, and
    matching across Cyrillic and Latin letters, so `ivan` finds `Иван` and `Iván`, and `Иван`
    finds `Ivan`. Cyrillic follows Bulgaria's official transliteration (`щ` is `sht`, `ъ` is `a`).
    At most 100 characters.
  - `level`: `none`, `viewer`, `contributor`, `editor` or `admin`, the highest of the user's roles,
    from the provider and assigned by hand.
  - `provider`: the id of the identity provider the user signs in with.
  - `status`: `pending`, `active` or `disabled`.

  `counts` holds how many users match per status (`pending`, `active`, `disabled`), with every
  filter but `status`, so a client shows them next to its status filter. Without filters they are
  the totals: `counts.pending` is the number of users who wait for approval. An unknown level,
  status, sort or order, a longer search, a limit out of range, or a cursor that is invalid or
  from another sort or order answer `400`.
- Sorting by name ignores the accents of Latin letters and keeps Cyrillic letters, so Latin names
  come first and Cyrillic ones follow in alphabetical order. Databases other than SQLite may put
  them in their own order.
- Each user shows when they first and last signed in (`firstSignIn`, `lastSignIn`). The first
  sign-in is when someone became a user. It is `null` for users who first signed in before the
  change history existed (before v0.3.0), because it is unknown.
- Every signed-in user reads their own account with `GET /api/v1/me`, also while it waits for
  approval or is disabled: the identity provider they sign in with (`provider`), their roles from
  the provider's claims (`claimRoles`) and assigned by hand (`manualRoles`), both merged in
  `roles`, when they first and last signed in (`firstSignIn`, `lastSignIn`), and what they may do
  right now (`permissions`).
- Administrators approve, disable and reactivate users and assign roles with
  `PATCH /api/v1/admin/users/{id}`. Nobody can change their own status or the root user's.
- Administrators delete users who wait for approval or
  are disabled with `DELETE /api/v1/admin/users/{id}`, for example a stranger who signed in, or
  someone who left the family. An active user must be disabled first (`409`,
  `urn:dulo:problem:user-active`), and nobody can delete themselves or the root user. Deleting
  ends the user's browser sessions and removes their authorizations, so their refresh tokens stop
  working, and API calls with an access token they still hold answer `401`. The change history
  keeps their earlier changes and records the deletion. If the person signs in again, they get a
  new account, which is pending or active as for any new user.
- Changes send the version they're based on in `If-Match` (the `ETag` of the last read), so a
  change to an outdated copy fails with 412 instead of overwriting someone else's change.

## Initial setup

A new server has no tree and no administrator. Until the setup is done, every API call
except the setup itself, `/api/v1/identity-providers`, `/api/v1/me` and the API description
answers **503** with the problem type `urn:dulo:problem:setup-required`.

The setup is protected by a **setup token**: the value of `dulo.setup.token`, or a random token
of 43 letters and digits (256 bits, and no `-` or `_`, so a double-click selects all of it) that
the server generates and logs on every start while the setup is pending. Whoever completes the
setup must be signed in and know the token, and becomes the **root** user, who may do everything,
whatever their roles.

<pre class="mermaid">
sequenceDiagram
    autonumber
    actor A as Administrator (web client)
    participant API as Dulo API
    participant Log as Server log
    API->>Log: Initial setup pending, setup token …
    A->>API: GET /api/v1/setup/status
    API-->>A: {"pending": true}
    A->>API: Signs in (see the sign-in flow)
    A->>API: GET /api/v1/setup/defaults, X-Dulo-Setup-Token: …
    API-->>A: Built-in roles, features, providers and their role mappings
    A->>API: GET /api/v1/setup/config, X-Dulo-Setup-Token: …
    API-->>A: The merged configuration, secrets masked
    A->>API: POST /api/v1/setup, Bearer …, X-Dulo-Setup-Token: … (tree, features)
    API->>API: Creates the tree, makes the caller root (one transaction)
    API-->>A: 201, the tree
</pre>

- `GET /api/v1/setup/status` is public. The defaults and the configuration need the setup token.
- `POST /api/v1/setup` needs an access token and the setup token. Its body has the tree's name,
  description and enabled features.
- The setup works once. Afterwards the setup endpoints answer 409 `urn:dulo:problem:setup-completed`.

## Testing with Postman

Postman supports the authorization code flow with PKCE.

1. Start a local identity provider that accepts any user name, the same one the integration tests
   use:

   ```sh
   docker run --rm -p 9090:8080 -e JSON_CONFIG='{"interactiveLogin": true}' \
     ghcr.io/navikt/mock-oauth2-server:7
   ```

2. Start the server with the development configuration
   [`deploy/dev/dulo.dev.yaml`](https://github.com/dulo-family/dulo-server/blob/main/deploy/dev/dulo.dev.yaml):

   ```sh
   DULO_CONFIG_FILE=deploy/dev/dulo.dev.yaml java -jar dulo-service/target/dulo-server-*.jar
   ```

   In IntelliJ, the shared run configuration **Dulo local with mock IdP** does steps 1 and 2.

3. In Postman, open the request's **Authorization** tab and choose **OAuth 2.0**:

   | Setting | Value |
   |---|---|
   | Grant type | Authorization Code (With PKCE) |
   | Callback URL | `https://oauth.pstmn.io/v1/callback`, with **Authorize using browser** on |
   | Auth URL | `http://localhost:8080/oauth2/authorize` |
   | Access Token URL | `http://localhost:8080/oauth2/token` |
   | Client ID | `dulo-web` |
   | Client Secret | leave empty |
   | Code Challenge Method | SHA-256 |
   | Scope | `openid` |
   | Client Authentication | Send client credentials in body |

   With several providers configured, add `idp` = `<providerId>` under **Advanced → Auth Request**.

4. Click **Get New Access Token**. The browser shows the mock provider's form. Enter any user name
   and, for an administrator, the claims `{"groups": ["dulo-admins"]}`. Postman receives the
   tokens.

5. Call the API, for example `GET http://localhost:8080/api/v1/me`.

   On a new server, complete the setup first: `POST http://localhost:8080/api/v1/setup` with the
   header `X-Dulo-Setup-Token: dev-setup-token` (set in the development configuration) and the
   body

   ```json
   {"name": "The Smiths", "enabledFeatures": ["people", "families", "tree-view"]}
   ```

   You become the root user. Until then, other calls such as `GET /api/v1/tree` answer 503.

6. Access tokens last 15 minutes. Postman refreshes them with the refresh token (turn on
   **Auto-refresh access token**, or click **Refresh** in the token manager). Refresh tokens are
   kept in the server's memory, so after a server restart click **Get New Access Token** again.

curl works too: open the authorize URL in a browser, take the `code` from the redirect, and post it
with the `code_verifier` to `/oauth2/token`.
