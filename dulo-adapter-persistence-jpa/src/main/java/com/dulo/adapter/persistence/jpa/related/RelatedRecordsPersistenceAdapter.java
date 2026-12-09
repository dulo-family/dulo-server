package com.dulo.adapter.persistence.jpa.related;

import com.dulo.core.related.port.in.EventSummary;
import com.dulo.core.related.port.in.FamilySummary;
import com.dulo.core.related.port.in.PersonSummary;
import com.dulo.core.related.port.in.PlaceSummary;
import com.dulo.core.related.port.in.RecordIds;
import com.dulo.core.related.port.in.RelatedRecords;
import com.dulo.core.related.port.out.RelatedRecordsRepository;
import com.dulo.domain.date.DateModifier;
import com.dulo.domain.date.GenealogicalDate;
import com.dulo.domain.date.PartialDate;
import com.dulo.domain.event.EventId;
import com.dulo.domain.event.EventType;
import com.dulo.domain.event.Participant;
import com.dulo.domain.event.ParticipantRole;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.family.RelationshipType;
import com.dulo.domain.person.NameType;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.person.PersonName;
import com.dulo.domain.person.Sex;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.place.PlaceType;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Reads each type of summary with one SQL statement, which finds everything that type needs: the
 * people the events and families name, the dates of their births and deaths, and the chain of
 * places around each place. The statements run on SQLite, PostgreSQL, MySQL and MariaDB.
 */
class RelatedRecordsPersistenceAdapter implements RelatedRecordsRepository {

    /**
     * The date columns of the event aliased {@code %1$s}, in the order {@link #date} reads them.
     */
    private static final String DATE_COLUMNS =
            "%1$s.date_modifier, %1$s.date_start_year, %1$s.date_start_month,"
                    + " %1$s.date_start_day, %1$s.date_end_year, %1$s.date_end_month,"
                    + " %1$s.date_end_day, %1$s.date_text";

    private static final String EVENTS =
            """
            select e.id, e.type, e.custom_type, %s, p.person_id, p.participant_role
            from event e
            left join event_participant p on p.event_id = e.id
            where e.id in (:events)
            order by e.id, p.position
            """
                    .formatted(DATE_COLUMNS.formatted("e"));

    private static final String FAMILIES =
            """
            select f.id, f.relationship_type, p.person_id
            from family f
            left join family_partner p on p.family_id = f.id
            where f.id in (:families)
            order by f.id, p.position
            """;

    /** The places and every place around them; {@code union} also ends loops of places. */
    private static final String PLACES =
            """
            with recursive around (id) as (
                select id from place where id in (:places)
                union
                select p.enclosed_by from place p join around a on p.id = a.id
                where p.enclosed_by is not null
            )
            select p.id, p.name, p.type, p.enclosed_by, p.custom_type
            from place p
            join around a on a.id = p.id
            """;

    /**
     * The people, and the dates of their births and deaths: of the earliest dated birth or death
     * event in which they are a principal, the event's id deciding between equal dates. {@code
     * %1$s} is the query that finds the ids of the people.
     */
    private static final String PEOPLE_WITH_LIFE_DATES =
            """
            with wanted (id) as (%1$s),
            life as (
                select ep.person_id, e.type, %2$s,
                    row_number() over (
                        partition by ep.person_id, e.type order by e.sort_key, e.id) as pick
                from event e
                join event_participant ep on ep.event_id = e.id
                where ep.participant_role = :principal
                    and e.type in (:lifeEvents)
                    and e.date_modifier is not null
                    and ep.person_id in (select id from wanted)
            )
            select p.id, p.sex, n.type, n.given, n.surname, n.prefix, n.suffix, n.nickname,
                %3$s, %4$s
            from person p
            join wanted w on w.id = p.id
            left join person_name n on n.person_id = p.id
            left join life b on b.person_id = p.id and b.type = :birth and b.pick = 1
            left join life d on d.person_id = p.id and d.type = :death and d.pick = 1
            order by p.id, n.position
            """;

    /** The people without dates; {@code %1$s} is the query that finds their ids. */
    private static final String PEOPLE =
            """
            with wanted (id) as (%1$s)
            select p.id, p.sex, n.type, n.given, n.surname, n.prefix, n.suffix, n.nickname
            from person p
            join wanted w on w.id = p.id
            left join person_name n on n.person_id = p.id
            order by p.id, n.position
            """;

    /** The column after the people's names. */
    private static final int AFTER_NAMES = 8;

    /** The number of date columns. */
    private static final int DATE_WIDTH = 8;

    private final EntityManager entityManager;

    RelatedRecordsPersistenceAdapter(final EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    private static <T> T known(
            final String what, final String key, final Function<String, Optional<T>> fromKey) {
        return fromKey.apply(key)
                .orElseThrow(
                        () -> new IllegalStateException("Unknown %s '%s'".formatted(what, key)));
    }

    private static @Nullable String text(final @Nullable Object[] row, final int column) {
        return (String) row[column];
    }

    private static String required(final @Nullable Object[] row, final int column) {
        final String value = text(row, column);
        if (value == null) {
            throw new IllegalStateException("Column %d is null".formatted(column));
        }
        return value;
    }

    /** Databases return integers as different types of numbers. */
    private static @Nullable Integer number(final @Nullable Object[] row, final int column) {
        final Object value = row[column];
        return value == null ? null : ((Number) value).intValue();
    }

    private static @Nullable PartialDate partialDate(final @Nullable Object[] row, final int at) {
        final Integer year = number(row, at);
        return year == null
                ? null
                : new PartialDate(year, number(row, at + 1), number(row, at + 2));
    }

    /** The date in the {@link #DATE_COLUMNS} from the column {@code at} on. */
    private static @Nullable GenealogicalDate date(final @Nullable Object[] row, final int at) {
        final String modifier = text(row, at);
        if (modifier == null) {
            return null;
        }
        return new GenealogicalDate(
                known("date modifier", modifier, DateModifier::fromKey),
                partialDate(row, at + 1),
                partialDate(row, at + 4),
                text(row, at + 7));
    }

    private static List<String> keys(final Collection<?> ids) {
        return ids.stream().map(Object::toString).toList();
    }

    @Override
    public RelatedRecords find(
            final RecordIds ids, final boolean withPeople, final boolean withLifeDates) {
        return new RelatedRecords(
                withPeople ? this.people(ids, withLifeDates) : Map.of(),
                this.families(ids.families()),
                this.places(ids.places()),
                this.events(ids.events()));
    }

    private Map<EventId, EventSummary> events(final Set<EventId> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        final Map<EventId, EventSummary> events = new LinkedHashMap<>();
        final Map<EventId, List<Participant>> participants = new HashMap<>();
        for (final @Nullable Object[] row : this.rows(EVENTS, Map.of("events", keys(ids)))) {
            final EventId id = EventId.parse(required(row, 0));
            final List<Participant> of = participants.computeIfAbsent(id, _ -> new ArrayList<>());
            final String person = text(row, 3 + DATE_WIDTH);
            if (person != null) {
                of.add(
                        new Participant(
                                PersonId.parse(person),
                                known(
                                        "participant role",
                                        required(row, 4 + DATE_WIDTH),
                                        ParticipantRole::fromKey)));
            }
            events.put(
                    id,
                    new EventSummary(
                            id,
                            known("event type", required(row, 1), EventType::fromKey),
                            text(row, 2),
                            date(row, 3),
                            of,
                            false));
        }
        return events;
    }

    private Map<FamilyId, FamilySummary> families(final Set<FamilyId> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        final Map<FamilyId, FamilySummary> families = new LinkedHashMap<>();
        final Map<FamilyId, List<PersonId>> partners = new HashMap<>();
        for (final @Nullable Object[] row : this.rows(FAMILIES, Map.of("families", keys(ids)))) {
            final FamilyId id = FamilyId.parse(required(row, 0));
            final List<PersonId> of = partners.computeIfAbsent(id, _ -> new ArrayList<>());
            final String partner = text(row, 2);
            if (partner != null) {
                of.add(PersonId.parse(partner));
            }
            families.put(
                    id,
                    new FamilySummary(
                            id,
                            of,
                            known("relationship type", required(row, 1), RelationshipType::fromKey),
                            false));
        }
        return families;
    }

    private Map<PlaceId, PlaceSummary> places(final Set<PlaceId> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        final Map<PlaceId, PlaceSummary> places = new HashMap<>();
        for (final @Nullable Object[] row : this.rows(PLACES, Map.of("places", keys(ids)))) {
            final PlaceId id = PlaceId.parse(required(row, 0));
            final String enclosedBy = text(row, 3);
            places.put(
                    id,
                    new PlaceSummary(
                            id,
                            required(row, 1),
                            known("place type", required(row, 2), PlaceType::fromKey),
                            text(row, 4),
                            enclosedBy == null ? null : PlaceId.parse(enclosedBy),
                            false));
        }
        return places;
    }

    /**
     * The people, the participants of the events, and the partners of the families.
     *
     * @param withLifeDates whether to read the dates of their births and deaths
     */
    private Map<PersonId, PersonSummary> people(final RecordIds ids, final boolean withLifeDates) {
        final List<String> wanted = new ArrayList<>();
        final Map<String, Object> parameters = new HashMap<>();
        if (!ids.people().isEmpty()) {
            wanted.add("select id from person where id in (:people)");
            parameters.put("people", keys(ids.people()));
        }
        if (!ids.events().isEmpty()) {
            wanted.add("select person_id from event_participant where event_id in (:events)");
            parameters.put("events", keys(ids.events()));
        }
        if (!ids.families().isEmpty()) {
            wanted.add("select person_id from family_partner where family_id in (:families)");
            parameters.put("families", keys(ids.families()));
        }
        if (wanted.isEmpty()) {
            return Map.of();
        }
        final String sql;
        if (withLifeDates) {
            sql =
                    PEOPLE_WITH_LIFE_DATES.formatted(
                            String.join(" union ", wanted),
                            DATE_COLUMNS.formatted("e"),
                            DATE_COLUMNS.formatted("b"),
                            DATE_COLUMNS.formatted("d"));
            parameters.put("principal", ParticipantRole.PRINCIPAL.key());
            parameters.put("lifeEvents", List.of(EventType.BIRTH.key(), EventType.DEATH.key()));
            parameters.put("birth", EventType.BIRTH.key());
            parameters.put("death", EventType.DEATH.key());
        } else {
            sql = PEOPLE.formatted(String.join(" union ", wanted));
        }
        final Map<PersonId, @Nullable Object[]> firstRows = new LinkedHashMap<>();
        final Map<PersonId, List<PersonName>> names = new HashMap<>();
        for (final @Nullable Object[] row : this.rows(sql, parameters)) {
            final PersonId id = PersonId.parse(required(row, 0));
            firstRows.putIfAbsent(id, row);
            final List<PersonName> of = names.computeIfAbsent(id, _ -> new ArrayList<>());
            final String type = text(row, 2);
            if (type != null) {
                of.add(
                        new PersonName(
                                known("name type", type, NameType::fromKey),
                                text(row, 3),
                                text(row, 4),
                                text(row, 5),
                                text(row, 6),
                                text(row, 7)));
            }
        }
        final Map<PersonId, PersonSummary> people = new HashMap<>();
        firstRows.forEach((id, row) ->
                people.put(
                        id,
                        new PersonSummary(
                                id,
                                names.get(id),
                                known("sex", required(row, 1), Sex::fromKey),
                                withLifeDates ? date(row, AFTER_NAMES) : null,
                                withLifeDates ? date(row, AFTER_NAMES + DATE_WIDTH) : null,
                                false)));
        return people;
    }

    /** The rows of the native query; any column may be null. */
    @SuppressWarnings("unchecked")
    private List<@Nullable Object[]> rows(final String sql, final Map<String, ?> parameters) {
        final Query query = this.entityManager.createNativeQuery(sql);
        parameters.forEach(query::setParameter);
        return query.getResultList();
    }
}
