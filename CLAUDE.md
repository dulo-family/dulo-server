# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Dulo is a self-hosted family tree app. This repository is the **server**: a Spring Boot 4 REST API
on Java 25, built with the Maven Wrapper. The web client lives in a separate repository, which also
builds the single Docker image (server + web client). This repository only releases the server JAR.

## Commands

```sh
./mvnw verify                                     # format check, unit, ArchUnit and integration tests (needs Docker)
./mvnw com.spotify.fmt:fmt-maven-plugin:format    # fix formatting; the build fails on unformatted code
./mvnw verify site site:stage                     # docs site in target/staging (Swagger UI, Javadoc, reports)
java -jar dulo-service/target/dulo-server-*.jar   # run locally, SQLite in ./data
```

Running one test. Use `-pl <module> -am`, because the enforcer's `reactorModuleConvergence` rule
fails a build with `-pl` alone:

```sh
# Unit test
./mvnw -pl dulo-service -am test -Dtest=ConfigPrecedenceTest -Dsurefire.failIfNoSpecifiedTests=false

# Integration test (*IT, run by Failsafe). PostgreSQL, MySQL and MariaDB ITs use Testcontainers.
./mvnw -pl dulo-service -am verify -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false \
  -Dit.test=SqliteApiIT -Dfailsafe.failIfNoSpecifiedTests=false
```

The build also runs `maven-dependency-plugin:analyze-only` with `failOnWarning`, so every directly
used dependency must be declared, and unused ones fail the build. Dependencies used without a
compile-time reference (starters, annotation processors, test engines) go in the module's own
`ignoredUnusedDeclaredDependencies`.

### Checked-in generated files

Tests fail when these are out of date. Regenerate them, don't edit them by hand:

- `schema/dulo-config.schema.json` (from `DuloProperties`):
  `./mvnw -pl dulo-service -am test -Dtest=ConfigSchemaTest -Dsurefire.failIfNoSpecifiedTests=false -Ddulo.schema.update=true`
- `api/openapi.json` (from the running app's springdoc output):
  `./mvnw -pl dulo-service -am test -Dtest=OpenApiDocumentTest -Dsurefire.failIfNoSpecifiedTests=false -Ddulo.openapi.update=true`

## Architecture

Hexagonal (onion) layout. Packages are `com.dulo.<layer>...`:

- `dulo-core`: the domain model and the use cases, in plain Java. Its only dependency is JSpecify.
  The domain and the core share the module but stay separate layers, which `ArchitectureTest`
  checks: the domain may not use the core.
  - `com.dulo.domain`: the domain model (records, value objects, `Ids` for UUIDv7).
  - `com.dulo.core`: use cases and ports, organized per context:
    - `port.in`: use case interfaces, such as `GetTreeUseCase`;
    - `port.out`: what the core needs, such as `TreeSettingsRepository`, `FeatureOverridesPort`
      and the shared `UnitOfWork`;
    - `service`: the implementations.

  Transactions go through the `UnitOfWork` port, not `@Transactional`.
- `dulo-adapter-persistence-jpa`: implements the outbound ports with JPA, Hibernate and Liquibase.
  One adapter covers SQLite, PostgreSQL and MySQL/MariaDB. The changelogs are in
  `src/main/resources/db/changelog/`. JPA entities never leave the adapter. `AbstractUpgradeIT`
  upgrades a filled database from the last release's changelog on all four databases;
  CONTRIBUTING.md ("Changing the database") says when to move it to a newer release.
- `dulo-adapter-identity`: Spring Security. Dulo is a client of the upstream identity providers
  (`oauth2Login`), its own OAuth2 authorization server (public client `dulo-web`, PKCE, refresh
  tokens rotated, JWTs with `sub` = Dulo user id), and the resource server for `/api/**`. It gets
  its settings as `IdentityAdapterSettings`, mapped from `DuloProperties` in
  `service/wiring/IdentityAdapterWiring`. Authorizations live in memory (`SignInAuthorizations`,
  which can remove those of a provider sign-in for back-channel logout, `BackChannelLogout`, or
  all of a user's when they are deleted, through the core's `SignInsPort`); the signing key is in
  the DB. The auth flow is documented in `src/site/markdown/authentication.md`.
- `dulo-adapter-rest`: Spring MVC controllers that only call `port.in` interfaces. Errors are
  RFC 9457 `ProblemDetail` responses with `urn:dulo:problem:*` types. It also holds the OpenAPI
  setup.
- `dulo-service`: the Spring Boot application, which builds `dulo-server-<version>.jar`. It holds:
  - the `@ConfigurationProperties("dulo")` records (`DuloProperties`);
  - the config report, logged on startup with masked secrets and every source of each value;
  - wiring: core services are plain classes, created as `@Bean`s in `wiring/CoreServicesConfiguration`;
  - all ArchUnit tests and integration tests.

Each adapter has one entry-point `@Configuration` (`IdentityAdapterConfiguration`,
`PersistenceJpaConfiguration`, `RestApiConfiguration`), and `DuloApplication` `@Import`s them explicitly. There is no
application-wide component scan. `ArchitectureTest` (with `onionArchitecture()`) enforces the
layers: the domain and core don't depend on frameworks, and adapters don't depend on each other.

### Configuration

Settings come from three places, in increasing order of precedence:

1. `application.yaml` defaults.
2. An optional external YAML file, `/config/dulo.yaml` or the path in `DULO_CONFIG_FILE`.
3. Environment variables.

Feature toggles have three states: when `dulo.features.<feature>` is unset, the administrator
decides (the value is stored in the DB). When it's set, the config forces the value. The core sees
forced values through `FeatureOverridesPort`.

### REST and OpenAPI

- Document endpoints with the Swagger annotations (`@Tag`, `@Operation`, `@ApiResponse`).
- The spec is served at `/api/v1/openapi.json`.
- Errors outside the controllers (Spring Security rejections, invalid authorization requests,
  unhandled exceptions) go to `/error`, where `ProblemErrorController` turns them into problem
  details. There is no HTML error page.
- Until the initial setup is done, `SetupRequiredInterceptor` answers 503 for everything under
  `/api/**` except `SetupWebConfiguration.OPEN_DURING_SETUP`. New endpoints are closed during the
  setup unless added there.
- Controllers get the caller as `java.security.Principal` and turn it into a `UserId` with
  `Callers.id`, so the REST adapter needs no Spring Security. Use cases check access through the
  core's `AccessPolicy`; `AccessDeniedException` becomes a 401/403 problem.
- Changes use optimistic locking over HTTP: the version is the `ETag`, and changes read
  `If-Match` with `Versions.fromIfMatch` (missing: 428, outdated: 412). Admin endpoints are under
  `/api/v1/admin/**`; CONTRIBUTING.md has the checklist for new endpoints.
- `RequiredRecordComponentsConverter` marks every response record component as required unless
  it's `@Nullable`. Enum keys are listed from the enum with `@KeysOf`, never typed out in
  `allowableValues`.
- Every list of objects is paged, filtered and sorted with a direction on the server:
  `?q=&<filters>&sort=&order=&limit=&after=` → `{items, next, total}` (`total`: how many match
  on all pages). Use cases take a `PageRequest` (`ListSort`, `SortOrder`, cursor position,
  limit); adapters read it with `Keyset.page` and count with `Keyset.count`, and controllers parse
  it with `ListParameters`. Lists are `asc` by default, change lists newest
  first. Rules in CONTRIBUTING.md.
- The spec's version is the API version (`OpenApiConfiguration.API_VERSION`), not the server
  version.

### Audit history

Every write use case records its changes through `ChangeRecorder.changeSet(caller)`, in its unit of
work, after storing the record. The events are complete (creations hold every field, changes the
differences, deletions every field), so replaying them rebuilds a record: a hybrid of event
sourcing where the tables stay the source of truth. Each record type has a `RecordFields` codec;
its field names are a stored format. Restore replays a record's events (`Replay`) and turns the
fields back into a record (`RestorableFields`); undeleting puts back the deletion's `removedLinks`.
Design and rules: `src/site/markdown/audit.md`.

## Conventions

The full list is in CONTRIBUTING.md ("Code style"), and the IntelliJ settings in `.idea/` define the
rest. The rules that are easy to get wrong:

- **`final`:** every parameter and local is `final`, including catch, for-each, pattern and
  try-with-resources variables.
- **`this.`:** instance calls are `this.`-qualified.
- **Utility classes:** `final`, with a private constructor.
- **Member order:** static fields, instance fields, constructors, static methods, instance
  methods, nested types. Fields go public, protected, package-private, then private.
- **Enums:** the last constant ends with `,`, and `;` goes on its own line.
- **Nullness:** every package has a `package-info.java` with JSpecify's `@NullMarked`, and values
  that may be null get `@Nullable`. Never annotate locals. Test fakes share the main package's
  `@NullMarked`, so mark their nullable fields `@Nullable`.
- **Unused variables:** name them `_`.
- **ArchUnit:** `@ArchTest` fields use CONSTANT_CASE names.
- **Spelling:** American English.
- **POM layout:**
  - dependencies go in `<!-- Internal dependencies -->`, `<!-- 3rd party dependencies -->` and
    `<!-- Test dependencies -->` sections, sorted by groupId, then artifactId;
  - versions, configuration and executions live only in `dependencyManagement` and
    `pluginManagement`;
  - keep a blank line between version properties, so a Dependabot bump changes one line;
  - the root POM gives every module JSpecify and the test dependencies they all use
    (`assertj-core`, `junit-jupiter-api`, `junit-jupiter-engine`, `junit-platform-launcher`), with
    the engine and the launcher in its `ignoredUnusedDeclaredDependencies`. Modules mark their own
    lists `combine.children="append"` so they don't replace the root's. A dependency only some
    modules use goes in their POMs.
- **Plugin versions:** don't set a version for plugins the Spring Boot parent manages. Pin the
  others as properties.
- **Runtime dependencies used in tests:** never make them test-scoped, because that drops them from
  the JAR. Use the module's `ignoredNonTestScopedDependencies` list instead.

## CI and releases

- CI (`.github/workflows/ci.yml`) runs on pull requests only. It runs the build, a JaCoCo coverage
  gate (85% of lines, 70% of branches, from `dulo-service/target/site/jacoco-aggregate`), a JAR
  smoke test, and a site build that fails on Javadoc warnings.
- Releases are started by hand with the `Release` workflow (major, minor or patch). It runs
  `maven-release-plugin` `release:prepare` with a GitHub App token. `release:perform` is never used.
  The workflow then attaches the attested JAR, `api/openapi.json` and the config schema to a GitHub
  release, and calls `docs.yml` to deploy the site to GitHub Pages.
- Branches are named `feat/*`, `fix/*` or `chore/*`, and pull requests are squash-merged.
