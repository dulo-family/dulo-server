package com.dulo.adapter.rest.person;

import com.dulo.adapter.rest.audit.ChangeEventResponse;
import com.dulo.adapter.rest.audit.HistoryParameters;
import com.dulo.adapter.rest.audit.RestoreRequest;
import com.dulo.adapter.rest.caller.Callers;
import com.dulo.adapter.rest.error.LinksProblem;
import com.dulo.adapter.rest.openapi.KeysOf;
import com.dulo.adapter.rest.openapi.SecuritySchemes;
import com.dulo.adapter.rest.paging.ListParameters;
import com.dulo.adapter.rest.paging.PageResponse;
import com.dulo.adapter.rest.related.PageWithRelated;
import com.dulo.adapter.rest.related.WithRelated;
import com.dulo.adapter.rest.version.Versions;
import com.dulo.core.person.port.in.ManagePeopleUseCase;
import com.dulo.core.related.port.in.RelatedRecords;
import com.dulo.domain.audit.ChangeSort;
import com.dulo.domain.person.Person;
import com.dulo.domain.person.PersonId;
import com.dulo.domain.person.PersonSort;
import com.dulo.domain.shared.SortOrder;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.security.Principal;
import java.time.Instant;

@Tag(
        name = "People",
        description =
                "The people of the tree and their names. Needs the people feature: view to read,"
                        + " create, edit and delete to change.")
@RestController
@RequestMapping("/api/v1/people")
@SecurityRequirement(name = SecuritySchemes.OAUTH2)
@ApiResponse(
        responseCode = "400",
        description =
                "An invalid id, body, sort, order, search, cursor or limit, or a cursor from"
                        + " another sort or order. The problem type is"
                        + " `urn:dulo:problem:validation`.",
        content =
                @Content(
                        mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                        schema = @Schema(implementation = ProblemDetail.class)))
@ApiResponse(
        responseCode = "403",
        description =
                "The caller lacks the access, or the feature is off. The problem type is"
                        + " `urn:dulo:problem:forbidden`, `urn:dulo:problem:feature-disabled`, or"
                        + " says why the account is not active.",
        content =
                @Content(
                        mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                        schema = @Schema(implementation = ProblemDetail.class)))
class PeopleController {

    private static final String BASE = "/api/v1/people";

    private final ManagePeopleUseCase people;

    PeopleController(final ManagePeopleUseCase people) {
        this.people = people;
    }

    private static WithRelated<PersonResponse> withRelated(final Person person) {
        return WithRelated.of(PersonResponse.from(person), RelatedRecords.none());
    }

    private static ResponseEntity<WithRelated<PersonResponse>> withETag(final Person person) {
        return ResponseEntity.ok().eTag(Versions.etag(person.version())).body(withRelated(person));
    }

    @Operation(
            summary = "List people",
            description =
                    "Sorted by the primary name, by default given name, then surname; people"
                            + " without a name come first. In pages.")
    @ApiResponse(responseCode = "200", description = "One page of people")
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    PageWithRelated<PersonResponse> people(
            final Principal principal,
            @Parameter(
                            description =
                                    "Only people whose names contain every word of this text."
                                            + " All names and all their parts count."
                                            + ListParameters.SEARCH_DESCRIPTION)
                    @RequestParam(name = "q")
                    final @Nullable String search,
            @Parameter(
                            description =
                                    "`given`: given name, then surname. `surname`: surname, then"
                                            + " given name. Accents don't count, and Cyrillic"
                                            + " names come after Latin ones.")
                    @KeysOf(PersonSort.class)
                    @RequestParam(defaultValue = "given")
                    final String sort,
            @Parameter(description = ListParameters.ORDER_DESCRIPTION)
                    @KeysOf(SortOrder.class)
                    @RequestParam(defaultValue = "asc")
                    final String order,
            @Parameter(description = ListParameters.AFTER_DESCRIPTION) @RequestParam
                    final @Nullable String after,
            @Parameter(description = PageResponse.LIMIT_DESCRIPTION)
                    @RequestParam(defaultValue = PageResponse.DEFAULT_LIMIT)
                    final int limit) {
        return PageWithRelated.from(
                this.people.people(
                        Callers.id(principal),
                        search,
                        ListParameters.page(PersonSort.class, sort, order, after, limit)),
                PersonResponse::from,
                RelatedRecords.none());
    }

    @Operation(summary = "Get a person")
    @ApiResponse(
            responseCode = "200",
            description = "The person",
            headers =
                    @Header(
                            name = HttpHeaders.ETAG,
                            description = "Version of the person",
                            schema = @Schema(type = "string")))
    @ApiResponse(
            responseCode = "404",
            description = "No such person. The problem type is `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(path = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<WithRelated<PersonResponse>> person(
            final Principal principal, @PathVariable final String id) {
        return withETag(this.people.person(Callers.id(principal), PersonId.parse(id)));
    }

    @Operation(summary = "Create a person")
    @ApiResponse(
            responseCode = "201",
            description = "The new person",
            headers = {
                @Header(
                        name = HttpHeaders.LOCATION,
                        description = "Path of the person",
                        schema = @Schema(type = "string")),
                @Header(
                        name = HttpHeaders.ETAG,
                        description = "Version of the person",
                        schema = @Schema(type = "string"))
            })
    @PostMapping(
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<WithRelated<PersonResponse>> createPerson(
            final Principal principal, @RequestBody final PersonRequest request) {
        final Person person = this.people.createPerson(Callers.id(principal), request.toContent());
        return ResponseEntity.created(URI.create(BASE + "/" + person.id()))
                .eTag(Versions.etag(person.version()))
                .body(withRelated(person));
    }

    @Operation(
            summary = "Replace a person",
            description =
                    "Replaces everything about the person, names included: values left out are"
                            + " removed.")
    @ApiResponse(
            responseCode = "200",
            description = "The changed person",
            headers =
                    @Header(
                            name = HttpHeaders.ETAG,
                            description = "New version of the person",
                            schema = @Schema(type = "string")))
    @ApiResponse(
            responseCode = "404",
            description = "No such person. The problem type is `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "412",
            description =
                    "The person changed since it was read. The problem type is"
                            + " `urn:dulo:problem:concurrent-modification`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "428",
            description =
                    "If-Match is missing. The problem type is"
                            + " `urn:dulo:problem:precondition-required`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @PutMapping(
            path = "/{id}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<WithRelated<PersonResponse>> replacePerson(
            final Principal principal,
            @PathVariable final String id,
            @Parameter(
                            in = ParameterIn.HEADER,
                            name = HttpHeaders.IF_MATCH,
                            description = Versions.IF_MATCH_DESCRIPTION,
                            required = true)
                    @RequestHeader(HttpHeaders.IF_MATCH)
                    final @Nullable String ifMatch,
            @RequestBody final PersonRequest request) {
        return withETag(
                this.people.replacePerson(
                        Callers.id(principal),
                        PersonId.parse(id),
                        Versions.fromIfMatch(ifMatch),
                        request.toContent()));
    }

    @Operation(
            summary = "Delete a person",
            description =
                    "Records that refer to the person make the deletion fail with 409, which lists"
                            + " them. Send `confirmed=true` to delete them anyway, removing those"
                            + " references.")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(
            responseCode = "404",
            description = "No such person. The problem type is `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "409",
            description =
                    "Other records refer to the person and the deletion isn't confirmed. The"
                            + " problem type is `urn:dulo:problem:has-links`. Its `links` member"
                            + " lists the references a confirmed deletion removes; `related` summarizes the records they name.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = LinksProblem.class)))
    @ApiResponse(
            responseCode = "412",
            description =
                    "The person changed since it was read. The problem type is"
                            + " `urn:dulo:problem:concurrent-modification`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "428",
            description =
                    "If-Match is missing. The problem type is"
                            + " `urn:dulo:problem:precondition-required`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @DeleteMapping(path = "/{id}")
    ResponseEntity<Void> deletePerson(
            final Principal principal,
            @PathVariable final String id,
            @Parameter(
                            in = ParameterIn.HEADER,
                            name = HttpHeaders.IF_MATCH,
                            description = Versions.IF_MATCH_DESCRIPTION,
                            required = true)
                    @RequestHeader(HttpHeaders.IF_MATCH)
                    final @Nullable String ifMatch,
            @Parameter(description = "Delete them even if other records refer to them.")
                    @RequestParam(defaultValue = "false")
                    final boolean confirmed) {
        this.people.deletePerson(
                Callers.id(principal),
                PersonId.parse(id),
                Versions.fromIfMatch(ifMatch),
                confirmed);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Restore a person",
            description =
                    "Brings the person back to the state they had right after a change from their"
                            + " history, as a new change: also a deleted person. A deleted person"
                            + " comes back into the families and events their deletion removed"
                            + " them from, where those still exist and have room."
                            + " Links that can't come back, such as to records that are gone,"
                            + " make it fail with 409, which lists them; send `confirmed=true` to"
                            + " restore without them. Needs edit access, or create access for a"
                            + " deleted person.")
    @ApiResponse(
            responseCode = "200",
            description = "The restored person",
            headers =
                    @Header(
                            name = HttpHeaders.ETAG,
                            description = "New version of the person",
                            schema = @Schema(type = "string")))
    @ApiResponse(
            responseCode = "404",
            description =
                    "The person never existed, or the change isn't their. The problem type is"
                            + " `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "409",
            description =
                    "Some links can't come back and the restore isn't confirmed. The problem type"
                            + " is `urn:dulo:problem:restore-conflict`. Its `links` member lists"
                            + " them: the other record and the field; `related` summarizes the records they name.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = LinksProblem.class)))
    @ApiResponse(
            responseCode = "412",
            description =
                    "The person changed since it was read. The problem type is"
                            + " `urn:dulo:problem:concurrent-modification`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "428",
            description =
                    "The person exists and If-Match is missing. The problem type is"
                            + " `urn:dulo:problem:precondition-required`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping(
            path = "/{id}/restore",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<WithRelated<PersonResponse>> restorePerson(
            final Principal principal,
            @PathVariable final String id,
            @Parameter(
                            in = ParameterIn.HEADER,
                            name = HttpHeaders.IF_MATCH,
                            description =
                                    "The version you saw, from the ETag. Required while the"
                                            + " person exists; leave it out for a deleted one.")
                    @RequestHeader(HttpHeaders.IF_MATCH)
                    final @Nullable String ifMatch,
            @Parameter(description = "Restore even if some links can't come back.")
                    @RequestParam(defaultValue = "false")
                    final boolean confirmed,
            @RequestBody final RestoreRequest request) {
        return withETag(
                this.people.restorePerson(
                        Callers.id(principal),
                        PersonId.parse(id),
                        request.toEventId(),
                        ifMatch == null ? null : Versions.fromIfMatch(ifMatch),
                        confirmed));
    }

    @Operation(
            summary = "Get a person's history",
            description =
                    "Every change to the person, also after they were deleted. In pages, newest first"
                            + " unless `order=asc`.")
    @ApiResponse(responseCode = "200", description = "One page of changes")
    @ApiResponse(
            responseCode = "400",
            description = HistoryParameters.BAD_REQUEST_DESCRIPTION,
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "404",
            description =
                    "The person never existed. The problem type is `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(path = "/{id}/history", produces = MediaType.APPLICATION_JSON_VALUE)
    PageResponse<ChangeEventResponse> personHistory(
            final Principal principal,
            @PathVariable final String id,
            @Parameter(description = HistoryParameters.ACTOR_DESCRIPTION) @RequestParam
                    final @Nullable String actor,
            @Parameter(description = HistoryParameters.FROM_DESCRIPTION) @RequestParam
                    final @Nullable Instant from,
            @Parameter(description = HistoryParameters.TO_DESCRIPTION) @RequestParam
                    final @Nullable Instant to,
            @Parameter(description = HistoryParameters.ORDER_DESCRIPTION)
                    @KeysOf(SortOrder.class)
                    @RequestParam(defaultValue = HistoryParameters.DEFAULT_ORDER)
                    final String order,
            @Parameter(description = ListParameters.AFTER_DESCRIPTION) @RequestParam
                    final @Nullable String after,
            @Parameter(description = PageResponse.LIMIT_DESCRIPTION)
                    @RequestParam(defaultValue = PageResponse.DEFAULT_LIMIT)
                    final int limit) {
        return PageResponse.from(
                this.people.personHistory(
                        Callers.id(principal),
                        PersonId.parse(id),
                        HistoryParameters.filter(actor, from, to),
                        ListParameters.page(ChangeSort.TIME, order, after, limit)),
                ChangeEventResponse::from);
    }
}
