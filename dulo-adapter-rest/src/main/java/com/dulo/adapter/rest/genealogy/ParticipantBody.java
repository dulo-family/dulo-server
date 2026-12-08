package com.dulo.adapter.rest.genealogy;

import com.dulo.adapter.rest.openapi.KeysOf;
import com.dulo.adapter.rest.request.RequestBodies;
import com.dulo.domain.event.Participant;
import com.dulo.domain.event.ParticipantRole;
import com.dulo.domain.person.PersonId;

import io.swagger.v3.oas.annotations.media.Schema;

/** A person who took part in an event. */
@Schema(name = "Participant")
public record ParticipantBody(
        @Schema(description = "The person's id.") String person,
        @KeysOf(ParticipantRole.class) String role) {

    public static ParticipantBody from(final Participant participant) {
        return new ParticipantBody(participant.person().toString(), participant.role().key());
    }

    /**
     * @throws IllegalArgumentException for missing or invalid values
     */
    public Participant toParticipant() {
        RequestBodies.requirePresent(
                "Every participant needs a 'person' and a 'role'", this.person, this.role);
        return new Participant(
                PersonId.parse(this.person),
                ParticipantRole.fromKey(this.role)
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Unknown participant role '%s'".formatted(this.role))));
    }
}
