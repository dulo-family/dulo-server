# Contributing

## Workflow

1. Open or pick an issue.
2. Create a branch from `main`:
   - `feat/<short-name>` for features
   - `fix/<short-name>` for bug fixes
   - `chore/<short-name>` for build, CI and dependency changes
3. Open a pull request.
4. Pull requests are squash-merged once checks pass and the PR is approved.

By contributing, you agree that your contributions are licensed under the same terms as the
project: the [GNU AGPL v3.0 or later](LICENSE) with the [additional permission](LICENSE-EXCEPTION) for
Liquibase.

## Versioning and releases

Dulo follows [semantic versioning](https://semver.org). Releases are started by hand, so one
release can bundle several merged pull requests:

1. In the Actions tab, open **Release** → **Run workflow** on `main` and pick the version type:
   - `major`: breaking changes
   - `minor`: new features
   - `patch`: bug fixes and internal changes only
2. `maven-release-plugin` (`release:prepare`) sets the version using the matching policy
   (`SemVerMajorRelease`, `SemVerMinorRelease` or `SemVerPatchDevelopment`) and runs the full build
   with all tests. If it passes, it commits the release version, tags it `vX.Y.Z`, commits the
   next `-SNAPSHOT` version and pushes. These commits are marked `[skip ci]`. If the build fails,
   nothing is committed or pushed.
3. A GitHub release is created with the JAR, the OpenAPI document and the config JSON Schema
   attached. The JAR gets a build provenance attestation.
4. The **Docs** workflow publishes the docs site of the release to GitHub Pages.

CI runs on pull requests only. `main` changes only through pull requests, and a release runs the
full build again before it publishes anything.

### Distribution

Dulo ships as one image with the server and the web client, built by the web client project. 
That build downloads the server JAR from a GitHub release and checks where it came from:

```sh
gh release download vX.Y.Z --repo dulo-family/dulo-server --pattern 'dulo-server-*.jar'
gh attestation verify dulo-server-X.Y.Z.jar --repo dulo-family/dulo-server
```

The JAR runs with `java -jar` on Java 25. It needs no extra JVM options.

### Repository setup

Release commits and tags are pushed by a GitHub App, so they show up as `<app-name>[bot]`
and not as a person. The workflow gets a token from the app that expires after one hour.

1. **Create the app:** [New GitHub App](https://github.com/settings/apps/new):
   - **Name:** e.g. `dulo-release`.
   - **Homepage URL:** the repository URL.
   - **Webhook:** uncheck **Active**.
   - **Repository permissions:** **Contents: Read and write** (Metadata: Read-only is added
     automatically). Nothing else.
   - **Where can this GitHub App be installed?** **Only on this account**.
2. **Generate a private key** on the app's page (**Private keys** → **Generate a private key**),
   and note the **Client ID** at the top of the page.
3. **Install the app** (**Install App**) on this repository only.
4. **Repository secrets and variables** (**Settings** → **Secrets and variables** → **Actions**):
   - Variable `RELEASE_APP_CLIENT_ID`: the app's Client ID.
   - Secret `RELEASE_APP_PRIVATE_KEY`: the full contents of the downloaded `.pem` file.
5. **Ruleset on `main`** (**Settings** → **Rules** → **Rulesets**):
   - Require a pull request, require the `CI` and `Docs` checks, block force
     pushes and deletion.
   - Turn on **Require branches to be up to date before merging**, so the code that lands on
     `main` is the code CI tested.
   - **Bypass list:** add the app (**Add bypass** → **Apps**) with **Always allow**, so it can
     push the release commits.

### Docs site

The docs site is the Maven site of the project: Swagger UI with the OpenAPI document, the Javadoc
of all modules, test and coverage reports, and project information. The **Docs** workflow deploys it to GitHub
Pages on every release. No branch is involved.

1. Turn on Pages: **Settings** → **Pages** → **Build and deployment** → **Source:** GitHub
   Actions.
2. Every release publishes the site. To publish or republish it in between: **Actions** →
   **Docs** → **Run workflow** from `main`, with a tag or `main` as the ref. The `github-pages`
   environment only accepts deployments from `main`, so always start it from `main`.

Build the site locally, then open `target/staging/index.html`:

```sh
./mvnw verify site site:stage
```

The site's menu is in `src/site/site.xml`, and the Swagger UI page in `src/site/resources/api/`.
The build adds the Swagger UI files and `api/openapi.json` next to it.

## Code style

- Java code uses Google Java Format with the AOSP style. The build fails on unformatted code; run
  `./mvnw com.spotify.fmt:fmt-maven-plugin:format` to fix it.
- The shared IntelliJ settings in `.idea/` (code style, inspections, required plugins) define the
  rest. In short:
  - Class members go in this order: static fields, instance fields, constructors, static
    methods, instance methods, nested types. Fields are ordered public, protected, package-private,
    then private.
  - Every parameter and local variable is `final`, including catch, for-each and pattern variables.
  - Instance method calls are qualified with `this.`.
  - Utility classes are `final` and have a private constructor.
  - The last enum constant ends with a comma and the `;` goes on its own line, so adding a constant
    changes one line.
- Every package has a `package-info.java` with JSpecify's `@NullMarked`. Mark values that may be
  null with `@Nullable`.
- Keep lists alphabetically sorted. In POMs, dependencies are grouped into internal, 3rd party and
  test sections, and sorted by groupId, then artifactId, within each section.
- In POMs, versions, configuration and executions go in `dependencyManagement` and
  `pluginManagement`. `dependencies` and `plugins` only name the artifact. Keep a blank line
  between version properties, so a Dependabot update changes one line.
- Declare every dependency the code uses directly. `maven-dependency-plugin` fails the build on
  used but undeclared and on declared but unused dependencies.
- Keep the architecture rules green (`ArchitectureTest`): the domain and the core must not
  depend on frameworks, the domain must not use the core, and adapters must not depend on each
  other.

## Adding an API endpoint

- The controller calls a `port.in` use case and gets the caller with `Callers.id(principal)`.
- The use case checks access in the core, inside its unit of work:
  `accessPolicy.require(caller, feature, access)` for a feature, or `requireActive(caller)` when
  every active user may do it. Never check permissions in the controller: other APIs, such as MCP
  later, call the same use cases.
- Until the initial setup is done, everything under `/api/**` answers 503. An endpoint that must
  work during the setup goes in `SetupWebConfiguration.OPEN_DURING_SETUP`, and one that needs no
  access token in `ApiSecurityConfiguration`.
- Resources that can change have a version. Responses send it as the `ETag`, and changes must send
  it back in `If-Match` (`Versions.fromIfMatch`): a missing header is a 428 problem, an outdated
  version a 412.
- Errors are problem details with a `urn:dulo:problem:*` type, mapped in `ApiExceptionHandler`.
  Document each response with `@ApiResponse`, then regenerate the OpenAPI document (below).
- Every write records its changes in the audit history: in the same unit of work, after storing
  the record, call `recorder.changeSet(caller)` and report the stored record with `created`,
  `changed` or `deleted`. A new record type needs a `RecordFields` codec. The
  [Audit history](src/site/markdown/audit.md) page explains the design and its rules.
- Every list of objects is paged, filtered and sorted on the server, never in the browser:
  - one page at a time: `?limit=&after=`, answered with `{items, next, total}` (`CursorPage` in
    the core, `PageResponse` in the REST adapter). `next` is an opaque cursor, null on the last
    page, and only reads on in the sort and order it was made for. `total` is how many items
    match the filters on all pages, so clients can say "42 places" and "15 of 42 shown";
  - `sort` names a `ListSort` (an enum of the list's sort keys; one value if the list has a
    single order), and `order` is `asc` or `desc`. Lists are `asc` by default; lists of changes
    (the audit log and the histories) are newest first. Ties are broken by id, in the same
    order;
  - filters are optional query parameters, and an empty one doesn't filter. A text search is
    `q`: every word must be found, folded with the domain's `SearchText` and matched against a
    stored search key;
  - use cases take a `PageRequest` (sort, order, position, limit) and answer with
    `PageRequest.page`. The repository returns a `PageRequest.Found` (the items and the total):
    the persistence adapter reads the items with `Keyset.page(...).list(...)` and the total with
    `Keyset.count(...)`, which leaves out the page's position. The controller builds the request
    with `ListParameters`.
- A family tree record that refers to other records answers with their summaries in `related`, so
  clients don't read them one by one. The use case reads them in its own unit of work with
  `RelatedRecordsReader`, from the `RecordIds` the records link to, and returns `Related<T>`; the
  controller answers with `WithRelated` for one record and `PageWithRelated` for a page.
  `HasLinksException` and `RestoreConflictException` carry the summaries of the records they name,
  which the `has-links` and `restore-conflict` problems add. A new kind of link goes in
  `RecordIds.linkedFrom` and in the SQL of `RelatedRecordsPersistenceAdapter`, and the field that
  holds it in its codec's `RecordFields.linkedRecords`.
- A page of changes (a record's history, the audit log) answers with `HistoryPage`, which
  `HistoryRelatedReader` builds: the users who made the changes, and the summaries of the changed
  records and of the records their values and removed links name. A deleted record's summary is
  replayed from its history and marked `deleted`. Its state is only in the events, so the reader
  reads in rounds, one per level of deleted records linking to deleted records, each batched by
  type; the controller answers with `HistoryPageResponse`.
- Add an integration test to `AbstractApiIT`, which runs on all four databases.

## Changing the database

- A response is read in one unit of work, and the database assembles what it can: joins,
  subqueries, recursive CTEs and window functions, as in `RelatedRecordsPersistenceAdapter`. Don't
  read ids in one query to feed the next one in Java. The SQL has to run on SQLite, PostgreSQL,
  MySQL and MariaDB.
- Add a new changelog file in `dulo-adapter-persistence-jpa/src/main/resources/db/changelog/changes/`,
  numbered after the last one. Never change a changeset that was released: Liquibase refuses to
  start when a checksum differs.
- On SQLite, Liquibase changes a table (`addColumn`, for example) by rebuilding it: it drops the
  table and creates it again. The drop deletes the rows of tables whose foreign keys cascade, such
  as `user_role` for `dulo_user`. Use plain SQL there, in a changeset with `dbms: sqlite` (SQLite
  adds a nullable column in place), and the Liquibase change in one with `dbms: "!sqlite"`, as
  `0007-first-sign-in.yaml` does.
- Values that SQL can't compute the same way on every database are filled in by a Liquibase
  `customChange` in Java: a subclass of `JdbcBackfill`, such as `UserKeysBackfill` (0008) or
  `PersonKeysBackfill` and `PlaceKeysBackfill` (0009), which store sort names and folded search
  keys made with the domain's `SearchText`. When those rules change, add a changeset that runs the
  backfills again, or the stored values stop matching what the server writes for new records.
- `AbstractUpgradeIT` (in the same module) tests the upgrade users run when they update the server,
  on all four databases. It migrates an empty database to the changelog of the last release that
  changed the database (`src/test/resources/db/upgrade/released.yaml`), fills every table with
  `released.sql`, lets the adapter migrate it to the current changelog, and reads every record
  back.
- A change that moves or converts data needs checks there that the data arrived. A new column or
  table needs nothing until its changeset is released.
- After a release that shipped new changesets, the next pull request that adds a changeset first
  moves the test to that release: include the released files in `released.yaml`, and fill their
  tables in `released.sql`, with values as that release writes them. The test fails when a table
  has no rows.

## Test coverage

`./mvnw verify` writes a coverage report per module and one for all modules together, including
the integration tests, to `dulo-service/target/site/jacoco-aggregate/`. CI fails when line coverage
drops below 85% or branch coverage below 70%.

## Configuration schema

`schema/dulo-config.schema.json` is generated from `DuloProperties`. A test fails when it is out
of date. Regenerate it with:

```sh
./mvnw -pl dulo-service -am test -Dtest=ConfigSchemaTest -Dsurefire.failIfNoSpecifiedTests=false -Ddulo.schema.update=true
```

## OpenAPI document

`api/openapi.json` describes the REST API. Clients generate their code from it, and the docs site
shows it. A test fails when it is out of date. Regenerate it with:

```sh
./mvnw -pl dulo-service -am test -Dtest=OpenApiDocumentTest -Dsurefire.failIfNoSpecifiedTests=false -Ddulo.openapi.update=true
```

Describe each endpoint with the Swagger annotations (`@Tag`, `@Operation`, `@ApiResponse`).
Response record components are required in the document unless they are `@Nullable`. A string
that holds the key of a domain enum gets `@KeysOf(TheEnum.class)`, on a record component or a
parameter, and the document lists the keys; don't spell them out in `allowableValues`. An optional
parameter is `@Nullable`, which Spring and springdoc read as not required, so it needs no
`required = false`. Request bodies check their required members with
`RequestBodies.requirePresent`: Jackson leaves a missing member null whatever the record declares.
