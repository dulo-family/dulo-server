package com.dulo.core.event.service;

import com.dulo.core.audit.recording.FieldReader;
import com.dulo.core.audit.recording.RestorableFields;
import com.dulo.core.related.port.in.RecordIds;
import com.dulo.domain.audit.EntityType;
import com.dulo.domain.date.DateModifier;
import com.dulo.domain.date.GenealogicalDate;
import com.dulo.domain.date.PartialDate;
import com.dulo.domain.event.Event;
import com.dulo.domain.event.EventId;
import com.dulo.domain.event.EventType;
import com.dulo.domain.event.Participant;
import com.dulo.domain.event.ParticipantRole;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.place.PlaceId;

import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Events in the audit history. */
public final class EventFields implements RestorableFields<Event> {

    public static final EventFields INSTANCE = new EventFields();

    /** The field that holds the place, as links name it. */
    public static final String PLACE = "place";

    /** The field that holds the family, as links name it. */
    public static final String FAMILY = "family";

    /** The field that holds the participants, as links name it. */
    public static final String PARTICIPANTS = "participants";

    private EventFields() {}

    /** A partial date as {@code {year, month, day}}, leaving out what is unknown. */
    private static @Nullable Map<String, Object> partialDate(final @Nullable PartialDate date) {
        if (date == null) {
            return null;
        }
        final Map<String, Object> parts = new LinkedHashMap<>();
        parts.put("year", date.year());
        if (date.month() != null) {
            parts.put("month", date.month());
        }
        if (date.day() != null) {
            parts.put("day", date.day());
        }
        return parts;
    }

    /** A date as {@code {modifier, start, end, text}}, leaving out what is missing. */
    private static @Nullable Map<String, Object> date(final @Nullable GenealogicalDate date) {
        if (date == null) {
            return null;
        }
        final Map<String, Object> parts = new LinkedHashMap<>();
        parts.put("modifier", date.modifier().key());
        final Map<String, Object> start = partialDate(date.start());
        if (start != null) {
            parts.put("start", start);
        }
        final Map<String, Object> end = partialDate(date.end());
        if (end != null) {
            parts.put("end", end);
        }
        if (date.text() != null) {
            parts.put("text", date.text());
        }
        return parts;
    }

    private static @Nullable PartialDate partialDate(final @Nullable Map<?, ?> parts) {
        if (parts == null) {
            return null;
        }
        final Integer year = FieldReader.optionalInt(parts, "year");
        if (year == null) {
            throw new IllegalArgumentException("A date needs a year");
        }
        return new PartialDate(
                year,
                FieldReader.optionalInt(parts, "month"),
                FieldReader.optionalInt(parts, "day"));
    }

    private static @Nullable GenealogicalDate date(final @Nullable Map<?, ?> parts) {
        if (parts == null) {
            return null;
        }
        return new GenealogicalDate(
                FieldReader.constant(
                        FieldReader.text(parts, "modifier"),
                        "date modifier",
                        DateModifier::fromKey),
                partialDate(FieldReader.optionalMap(parts, "start")),
                partialDate(FieldReader.optionalMap(parts, "end")),
                FieldReader.optionalText(parts, "text"));
    }

    @Override
    public EntityType entityType() {
        return EntityType.EVENT;
    }

    @Override
    public String id(final Event event) {
        return event.id().toString();
    }

    @Override
    public long version(final Event event) {
        return event.version();
    }

    /** Participants are a list of {@code {person, role}}. */
    @Override
    public Map<String, @Nullable Object> fields(final Event event) {
        final PlaceId place = event.place();
        final FamilyId family = event.family();
        final Map<String, @Nullable Object> fields = new LinkedHashMap<>();
        fields.put("type", event.type().key());
        fields.put("customType", event.customType());
        fields.put("date", date(event.date()));
        fields.put(PLACE, place == null ? null : place.toString());
        fields.put(FAMILY, family == null ? null : family.toString());
        fields.put("description", event.description());
        fields.put(
                PARTICIPANTS,
                event.participants().stream()
                        .map(participant ->
                                Map.of(
                                        "person", participant.person().toString(),
                                        "role", participant.role().key()))
                        .toList());
        return fields;
    }

    /** The participants, the place and the family. */
    @Override
    public RecordIds linkedRecords(final Map<String, Object> fields) {
        return new RecordIds(
                Set.copyOf(
                        FieldReader.list(
                                fields,
                                PARTICIPANTS,
                                participant ->
                                        PersonId.parse(
                                                FieldReader.text(
                                                        FieldReader.asMap(participant),
                                                        "person")))),
                Optional.ofNullable(FieldReader.optionalText(fields, FAMILY))
                        .map(family -> Set.of(FamilyId.parse(family)))
                        .orElse(Set.of()),
                Optional.ofNullable(FieldReader.optionalText(fields, PLACE))
                        .map(place -> Set.of(PlaceId.parse(place)))
                        .orElse(Set.of()),
                Set.of());
    }

    @Override
    public Event fromFields(final String id, final Map<String, Object> fields) {
        final String place = FieldReader.optionalText(fields, PLACE);
        final String family = FieldReader.optionalText(fields, FAMILY);
        return new Event(
                EventId.parse(id),
                FieldReader.constant(
                        FieldReader.text(fields, "type"), "event type", EventType::fromKey),
                FieldReader.optionalText(fields, "customType"),
                date(FieldReader.optionalMap(fields, "date")),
                place == null ? null : PlaceId.parse(place),
                family == null ? null : FamilyId.parse(family),
                FieldReader.optionalText(fields, "description"),
                FieldReader.list(
                        fields,
                        PARTICIPANTS,
                        element -> {
                            final Map<?, ?> participant = FieldReader.asMap(element);
                            return new Participant(
                                    PersonId.parse(FieldReader.text(participant, "person")),
                                    FieldReader.constant(
                                            FieldReader.text(participant, "role"),
                                            "participant role",
                                            ParticipantRole::fromKey));
                        }),
                0);
    }
}
