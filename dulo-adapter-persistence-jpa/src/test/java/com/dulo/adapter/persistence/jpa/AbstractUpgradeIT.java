package com.dulo.adapter.persistence.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import com.dulo.core.access.port.out.UserRepository;
import com.dulo.core.audit.port.out.ChangeEventRepository;
import com.dulo.core.event.port.out.EventRepository;
import com.dulo.core.family.port.out.FamilyRepository;
import com.dulo.core.identity.port.out.SigningKeyRepository;
import com.dulo.core.person.port.out.PersonRepository;
import com.dulo.core.place.port.out.PlaceRepository;
import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.core.shared.port.out.UnitOfWork;
import com.dulo.core.tree.port.out.TreeSettingsRepository;
import com.dulo.domain.access.Role;
import com.dulo.domain.audit.ChangeEvent;
import com.dulo.domain.audit.ChangeEventId;
import com.dulo.domain.audit.ChangeKind;
import com.dulo.domain.audit.EntityType;
import com.dulo.domain.audit.FieldChange;
import com.dulo.domain.audit.Link;
import com.dulo.domain.date.DateModifier;
import com.dulo.domain.date.GenealogicalDate;
import com.dulo.domain.date.PartialDate;
import com.dulo.domain.event.Event;
import com.dulo.domain.event.EventId;
import com.dulo.domain.event.EventType;
import com.dulo.domain.event.Participant;
import com.dulo.domain.event.ParticipantRole;
import com.dulo.domain.family.Child;
import com.dulo.domain.family.ChildRelation;
import com.dulo.domain.family.Family;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.family.RelationshipType;
import com.dulo.domain.feature.Feature;
import com.dulo.domain.identity.SigningKey;
import com.dulo.domain.person.NameType;
import com.dulo.domain.person.Person;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.person.PersonName;
import com.dulo.domain.person.PersonSort;
import com.dulo.domain.person.Sex;
import com.dulo.domain.place.Coordinates;
import com.dulo.domain.place.Place;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.place.PlaceSort;
import com.dulo.domain.place.PlaceType;
import com.dulo.domain.shared.SortOrder;
import com.dulo.domain.tree.TreeId;
import com.dulo.domain.tree.TreeSettings;
import com.dulo.domain.user.ExternalIdentity;
import com.dulo.domain.user.User;
import com.dulo.domain.user.UserId;
import com.dulo.domain.user.UserQuery;
import com.dulo.domain.user.UserSort;
import com.dulo.domain.user.UserStatus;

import liquibase.integration.spring.SpringLiquibase;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.JdbcDatabaseContainer;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import javax.sql.DataSource;

/**
 * Upgrades a database that the last release filled, the way users update the server: migrates an
 * empty database to the released changelog ({@code db/upgrade/released.yaml}), fills every table
 * ({@code db/upgrade/released.sql}), then starts the persistence adapter, which migrates it to the
 * current changelog on startup. The tests then read every record back through the adapter.
 * Subclasses choose the database.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class AbstractUpgradeIT {

    private static final String RELEASED_CHANGELOG = "classpath:db/upgrade/released.yaml";
    private static final String RELEASED_DATA = "db/upgrade/released.sql";

    private static final UserId IVAN_USER = userId(101);

    private static final PlaceId BULGARIA = new PlaceId(uuid(201));
    private static final PlaceId SOFIA = new PlaceId(uuid(202));

    private static final PersonId IVAN = new PersonId(uuid(301));
    private static final PersonId MARIA = new PersonId(uuid(302));
    private static final PersonId ELENA = new PersonId(uuid(303));

    private static final FamilyId FAMILY = new FamilyId(uuid(401));

    private @Nullable ConfigurableApplicationContext server;

    /** Ids of the fixture are UUIDv7 with only the last part changing. */
    private static UUID uuid(final int number) {
        return UUID.fromString("019a1e00-0000-7000-8000-%012d".formatted(number));
    }

    private static UserId userId(final int number) {
        return new UserId(uuid(number));
    }

    private static EventId eventId(final int number) {
        return new EventId(uuid(number));
    }

    private static Instant utc(final String timestamp) {
        return Instant.parse(timestamp);
    }

    private static void migrate(final DataSource dataSource, final String changelog)
            throws Exception {
        final SpringLiquibase liquibase = new SpringLiquibase();
        liquibase.setDataSource(dataSource);
        liquibase.setChangeLog(changelog);
        liquibase.setResourceLoader(new DefaultResourceLoader());
        liquibase.afterPropertiesSet();
    }

    /** The tables of the schema in lowercase, other than Liquibase's and SQLite's own. */
    private static List<String> tables(final DataSource dataSource) throws SQLException {
        final List<String> tables = new ArrayList<>();
        try (final Connection connection = dataSource.getConnection();
                final ResultSet result =
                        connection
                                .getMetaData()
                                .getTables(
                                        connection.getCatalog(),
                                        connection.getSchema(),
                                        "%",
                                        new String[] {"TABLE"})) {
            while (result.next()) {
                tables.add(result.getString("TABLE_NAME").toLowerCase(Locale.ROOT));
            }
        }
        return tables.stream()
                .filter(name ->
                        !name.startsWith("databasechangelog") && !name.startsWith("sqlite_"))
                .sorted()
                .toList();
    }

    /** The tables of the schema without a row, other than Liquibase's and SQLite's own. */
    private static List<String> emptyTables(final DataSource dataSource) throws SQLException {
        final JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        return tables(dataSource).stream()
                .filter(table ->
                        Long.valueOf(0)
                                .equals(
                                        jdbc.queryForObject(
                                                "SELECT COUNT(*) FROM " + table, Long.class)))
                .toList();
    }

    /** The database to upgrade. Called once, before the tests. */
    abstract Database database();

    /**
     * Scripts that run after {@code released.sql}, for data the last release stores in a way of its
     * own on this database.
     */
    List<String> releasedDataOfThisDatabase() {
        return List.of();
    }

    @BeforeAll
    void upgradeTheLastRelease() throws Exception {
        final Database database = this.database();
        final DataSource dataSource =
                new DriverManagerDataSource(
                        database.url(), database.username(), database.password());
        migrate(dataSource, RELEASED_CHANGELOG);
        final ResourceDatabasePopulator data =
                new ResourceDatabasePopulator(new ClassPathResource(RELEASED_DATA));
        this.releasedDataOfThisDatabase()
                .forEach(script -> data.addScript(new ClassPathResource(script)));
        data.setSqlScriptEncoding("UTF-8");
        data.execute(dataSource);
        assertThat(emptyTables(dataSource))
                .as("Tables of the released schema that %s doesn't fill", RELEASED_DATA)
                .isEmpty();

        this.server =
                new SpringApplicationBuilder(Persistence.class)
                        .web(WebApplicationType.NONE)
                        .properties(
                                Map.of(
                                        "spring.datasource.url",
                                        database.url(),
                                        "spring.datasource.username",
                                        database.username(),
                                        "spring.datasource.password",
                                        database.password(),
                                        // As in dulo-service's application.yaml.
                                        "spring.jpa.properties.hibernate.jdbc.time_zone",
                                        "UTC",
                                        "spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type",
                                        "TIMESTAMP",
                                        "spring.liquibase.change-log",
                                        "classpath:db/changelog/db.changelog-master.yaml",
                                        "spring.main.banner-mode",
                                        "off"))
                        .run();
    }

    @AfterAll
    void stopServer() {
        Optional.ofNullable(this.server).ifPresent(ConfigurableApplicationContext::close);
    }

    @Test
    void keepsTheTree() {
        assertThat(this.read(() -> this.bean(TreeSettingsRepository.class).find()))
                .contains(
                        new TreeSettings(
                                new TreeId(uuid(1)),
                                "Петрови",
                                "The Petrov family",
                                Set.of(
                                        Feature.ADMINISTRATION,
                                        Feature.EVENTS,
                                        Feature.PEOPLE,
                                        Feature.TREE_VIEW),
                                3));
    }

    @Test
    void keepsTheUsers() {
        assertThat(
                        this.read(() ->
                                this.bean(UserRepository.class)
                                        .find(
                                                UserQuery.all(),
                                                new PageRequest<>(
                                                        UserSort.FIRST_SIGN_IN,
                                                        SortOrder.ASC,
                                                        null,
                                                        10))
                                        .items()))
                .containsExactly(
                        new User(
                                IVAN_USER,
                                new ExternalIdentity("google", "subject-ivan"),
                                "ivan@example.com",
                                "Иван Петров",
                                UserStatus.ACTIVE,
                                true,
                                Set.of(Role.ADMIN),
                                Set.of(Role.EDITOR),
                                // Signed in before the change history, so unknown.
                                null,
                                utc("2026-11-21T08:00:00Z"),
                                4),
                        new User(
                                userId(102),
                                new ExternalIdentity("keycloak", "subject-maria"),
                                null,
                                null,
                                UserStatus.PENDING,
                                false,
                                Set.of(),
                                Set.of(),
                                // From the created entry in the change history.
                                utc("2026-11-22T09:30:00Z"),
                                utc("2026-11-22T09:30:00Z"),
                                0),
                        new User(
                                userId(103),
                                new ExternalIdentity("keycloak", "subject-elena"),
                                "elena@example.com",
                                "Elena",
                                UserStatus.DISABLED,
                                false,
                                Set.of(),
                                // The custom role is gone.
                                Set.of(),
                                // The created entry, not the later change.
                                utc("2026-11-19T07:00:00Z"),
                                utc("2026-11-23T10:45:00Z"),
                                2));
    }

    @Test
    void computesTheUsersSortNamesAndSearchKeys() {
        final UserRepository users = this.bean(UserRepository.class);

        // No name or email first, then Latin, then Cyrillic.
        assertThat(
                        this.read(() ->
                                users.find(
                                                UserQuery.all(),
                                                new PageRequest<>(
                                                        UserSort.NAME, SortOrder.ASC, null, 10))
                                        .items()))
                .extracting(User::id)
                .containsExactly(userId(102), userId(103), IVAN_USER);

        // Cyrillic in the name, Latin in the search.
        assertThat(
                        this.read(() ->
                                users.find(
                                                new UserQuery(
                                                        List.of("petrov", "ivan@"),
                                                        null,
                                                        null,
                                                        null),
                                                new PageRequest<>(
                                                        UserSort.FIRST_SIGN_IN,
                                                        SortOrder.ASC,
                                                        null,
                                                        10))
                                        .items()))
                .extracting(User::id)
                .containsExactly(IVAN_USER);
        assertThat(
                        this.read(() ->
                                users.find(
                                                new UserQuery(List.of("elena"), null, null, null),
                                                new PageRequest<>(
                                                        UserSort.FIRST_SIGN_IN,
                                                        SortOrder.ASC,
                                                        null,
                                                        10))
                                        .items()))
                .extracting(User::id)
                .containsExactly(userId(103));
    }

    @Test
    void computesThePeoplesAndPlacesFoldedNames() {
        final PersonRepository people = this.bean(PersonRepository.class);
        final PlaceRepository places = this.bean(PlaceRepository.class);

        // Latin searches find Cyrillic names, in any of a person's names.
        assertThat(
                        this.read(() ->
                                people.find(
                                                List.of("ivan"),
                                                new PageRequest<>(
                                                        PersonSort.GIVEN, SortOrder.ASC, null, 10))
                                        .items()))
                .extracting(Person::id)
                .containsExactly(MARIA, IVAN);
        assertThat(
                        this.read(() ->
                                people.find(
                                                List.of("petrov", "mimi"),
                                                new PageRequest<>(
                                                        PersonSort.GIVEN, SortOrder.ASC, null, 10))
                                        .items()))
                .extracting(Person::id)
                .containsExactly(MARIA);
        assertThat(
                        this.read(() ->
                                people.find(
                                                List.of(),
                                                new PageRequest<>(
                                                        PersonSort.SURNAME,
                                                        SortOrder.DESC,
                                                        null,
                                                        10))
                                        .items()))
                .extracting(Person::id)
                .containsExactly(IVAN, MARIA, ELENA);
        assertThat(
                        this.read(() ->
                                places.find(
                                                List.of("balgar"),
                                                null,
                                                Set.of(),
                                                new PageRequest<>(
                                                        PlaceSort.NAME, SortOrder.ASC, null, 10))
                                        .items()))
                .extracting(Place::id)
                .containsExactly(BULGARIA);
        assertThat(
                        this.read(() ->
                                places.find(
                                                List.of(),
                                                null,
                                                Set.of(),
                                                new PageRequest<>(
                                                        PlaceSort.NAME, SortOrder.ASC, null, 10))
                                        .items()))
                .extracting(Place::id)
                .containsExactly(SOFIA, BULGARIA);
        assertThat(
                        this.read(() ->
                                places.find(
                                                List.of(),
                                                null,
                                                Set.of(PlaceType.COUNTRY, PlaceType.REGION),
                                                new PageRequest<>(
                                                        PlaceSort.NAME, SortOrder.ASC, null, 10))
                                        .items()))
                .extracting(Place::id)
                .containsExactly(BULGARIA);
    }

    @Test
    void countsWhatTheListsFindOnAllPages() {
        final PersonRepository people = this.bean(PersonRepository.class);
        final PlaceRepository places = this.bean(PlaceRepository.class);
        final UserRepository users = this.bean(UserRepository.class);

        // One item a page: the totals are of every page, with the filters.
        assertThat(
                        this.read(() ->
                                        people.find(
                                                List.of(),
                                                new PageRequest<>(
                                                        PersonSort.GIVEN, SortOrder.ASC, null, 1)))
                                .total())
                .isEqualTo(3);
        assertThat(
                        this.read(() ->
                                        people.find(
                                                List.of("ivan"),
                                                new PageRequest<>(
                                                        PersonSort.GIVEN, SortOrder.ASC, null, 1)))
                                .total())
                .isEqualTo(2);
        assertThat(
                        this.read(() ->
                                        places.find(
                                                List.of(),
                                                null,
                                                Set.of(),
                                                new PageRequest<>(
                                                        PlaceSort.NAME, SortOrder.ASC, null, 1)))
                                .total())
                .isEqualTo(2);
        assertThat(
                        this.read(() ->
                                        users.find(
                                                new UserQuery(List.of("elena"), null, null, null),
                                                new PageRequest<>(
                                                        UserSort.NAME, SortOrder.ASC, null, 1)))
                                .total())
                .isEqualTo(1);
    }

    @Test
    void dropsTheRoleTables() throws SQLException {
        assertThat(tables(this.bean(DataSource.class)))
                .contains("dulo_user", "user_role")
                .doesNotContain("dulo_role", "role_permission");
    }

    @Test
    void keepsTheSigningKey() {
        assertThat(this.read(() -> this.bean(SigningKeyRepository.class).findCurrent()))
                .contains(
                        new SigningKey(
                                "key-1",
                                "{\"kty\":\"RSA\",\"kid\":\"key-1\",\"n\":\"AQAB\",\"e\":\"AQAB\"}",
                                utc("2026-11-20T10:00:00Z")));
    }

    @Test
    void keepsTheAuditHistory() {
        assertThat(
                        this.read(() ->
                                this.bean(ChangeEventRepository.class)
                                        .history(EntityType.PERSON, IVAN.toString())))
                .containsExactly(
                        new ChangeEvent(
                                new ChangeEventId(uuid(601)),
                                1,
                                utc("2026-11-20T10:15:30.123Z"),
                                IVAN_USER,
                                EntityType.PERSON,
                                IVAN.toString(),
                                0,
                                ChangeKind.CREATED,
                                uuid(701),
                                List.of(
                                        new FieldChange("sex", null, "male"),
                                        new FieldChange("notes", null, "Teacher")),
                                List.of()));
        assertThat(
                        this.read(() ->
                                this.bean(ChangeEventRepository.class)
                                        .history(EntityType.PLACE, uuid(299).toString())))
                .containsExactly(
                        new ChangeEvent(
                                new ChangeEventId(uuid(602)),
                                2,
                                utc("2026-11-20T10:16:00.456Z"),
                                IVAN_USER,
                                EntityType.PLACE,
                                uuid(299).toString(),
                                1,
                                ChangeKind.DELETED,
                                uuid(702),
                                List.of(new FieldChange("name", "Пловдив", null)),
                                List.of(
                                        new Link(
                                                EntityType.EVENT, uuid(504).toString(), "place"))));
    }

    @Test
    void keepsThePlaces() {
        assertThat(this.read(() -> this.bean(PlaceRepository.class).find(BULGARIA)))
                .contains(new Place(BULGARIA, "България", PlaceType.COUNTRY, null, null, null, 0));
        assertThat(this.read(() -> this.bean(PlaceRepository.class).find(SOFIA)))
                .contains(
                        new Place(
                                SOFIA,
                                "Sofia",
                                PlaceType.CITY,
                                null,
                                new Coordinates(42.6977, 23.3219),
                                BULGARIA,
                                2));
    }

    @Test
    void keepsThePeople() {
        assertThat(this.read(() -> this.bean(PersonRepository.class).find(IVAN)))
                .contains(
                        new Person(
                                IVAN,
                                List.of(
                                        new PersonName(
                                                NameType.BIRTH,
                                                "Иван",
                                                "Петров",
                                                null,
                                                null,
                                                null)),
                                Sex.MALE,
                                "Teacher",
                                1));
        assertThat(this.read(() -> this.bean(PersonRepository.class).find(MARIA)))
                .contains(
                        new Person(
                                MARIA,
                                List.of(
                                        new PersonName(
                                                NameType.MARRIED,
                                                "Maria",
                                                "Petrova",
                                                "Dr.",
                                                null,
                                                "Mimi"),
                                        new PersonName(
                                                NameType.BIRTH,
                                                "Maria",
                                                "Ivanova",
                                                null,
                                                null,
                                                null)),
                                Sex.FEMALE,
                                null,
                                0));
        assertThat(this.read(() -> this.bean(PersonRepository.class).find(ELENA)))
                .contains(
                        new Person(
                                ELENA,
                                List.of(
                                        new PersonName(
                                                NameType.BIRTH,
                                                "Elena",
                                                "Petrova",
                                                null,
                                                "Jr.",
                                                null)),
                                Sex.FEMALE,
                                null,
                                0));
    }

    @Test
    void keepsTheFamilies() {
        assertThat(this.read(() -> this.bean(FamilyRepository.class).find(FAMILY)))
                .contains(
                        new Family(
                                FAMILY,
                                List.of(IVAN, MARIA),
                                RelationshipType.MARRIED,
                                List.of(new Child(ELENA, ChildRelation.BIRTH)),
                                1));
    }

    @Test
    void keepsTheEvents() {
        assertThat(this.read(() -> this.bean(EventRepository.class).find(eventId(501))))
                .contains(
                        new Event(
                                eventId(501),
                                EventType.MARRIAGE,
                                null,
                                GenealogicalDate.exact(new PartialDate(1990, 6, 16)),
                                SOFIA,
                                FAMILY,
                                null,
                                List.of(
                                        new Participant(IVAN, ParticipantRole.PRINCIPAL),
                                        new Participant(MARIA, ParticipantRole.PRINCIPAL)),
                                0));
        assertThat(this.read(() -> this.bean(EventRepository.class).find(eventId(502))))
                .contains(
                        new Event(
                                eventId(502),
                                EventType.BIRTH,
                                null,
                                new GenealogicalDate(
                                        DateModifier.ABOUT,
                                        new PartialDate(1992, 3, null),
                                        null,
                                        null),
                                SOFIA,
                                null,
                                "Born at home",
                                List.of(
                                        new Participant(ELENA, ParticipantRole.PRINCIPAL),
                                        new Participant(MARIA, ParticipantRole.OTHER)),
                                1));
        assertThat(this.read(() -> this.bean(EventRepository.class).find(eventId(503))))
                .contains(
                        new Event(
                                eventId(503),
                                EventType.CUSTOM,
                                "Name day",
                                new GenealogicalDate(
                                        DateModifier.EXACT, null, null, "every spring"),
                                null,
                                null,
                                null,
                                List.of(new Participant(IVAN, ParticipantRole.PRINCIPAL)),
                                0));
        assertThat(this.read(() -> this.bean(EventRepository.class).find(eventId(504))))
                .contains(
                        new Event(
                                eventId(504),
                                EventType.RESIDENCE,
                                null,
                                new GenealogicalDate(
                                        DateModifier.BETWEEN,
                                        new PartialDate(1995, null, null),
                                        new PartialDate(2001, 5, null),
                                        null),
                                BULGARIA,
                                null,
                                null,
                                List.of(
                                        new Participant(IVAN, ParticipantRole.PRINCIPAL),
                                        new Participant(MARIA, ParticipantRole.PRINCIPAL)),
                                0));
    }

    /** The upgraded server's bean of the given type. */
    <T> T bean(final Class<T> type) {
        return Objects.requireNonNull(this.server, "server").getBean(type);
    }

    /** Reads in a transaction, as the core's use cases do. */
    private <T> T read(final Supplier<T> work) {
        return this.bean(UnitOfWork.class).read(work);
    }

    /** Where the database is and how to sign in to it. */
    record Database(String url, String username, String password) {

        static Database of(final JdbcDatabaseContainer<?> container) {
            return new Database(
                    container.getJdbcUrl(), container.getUsername(), container.getPassword());
        }
    }

    /** The persistence adapter on its own, set up as the server sets it up. */
    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import(PersistenceJpaConfiguration.class)
    static class Persistence {}
}
