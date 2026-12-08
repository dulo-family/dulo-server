package com.dulo.adapter.rest.family;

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
import com.dulo.core.family.port.in.ManageFamiliesUseCase;
import com.dulo.core.related.port.in.Related;
import com.dulo.domain.audit.ChangeSort;
import com.dulo.domain.family.Family;
import com.dulo.domain.family.FamilyId;
import com.dulo.domain.family.FamilySort;
import com.dulo.domain.person.PersonId;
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
        name = "Families",
        description =
                "Partners and their children. Needs the families feature: view to read, create,"
                        + " edit and delete to change.")
@RestController
@RequestMapping("/api/v1/families")
@SecurityRequirement(name = SecuritySchemes.OAUTH2)
@ApiResponse(
        responseCode = "400",
        description =
                "An invalid id, body, order, search, cursor or limit, or a cursor from another"
                        + " order. The problem type is `urn:dulo:problem:validation`.",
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
class FamiliesController {

    private static final String BASE = "/api/v1/families";

    private final ManageFamiliesUseCase families;

    FamiliesController(final ManageFamiliesUseCase families) {
        this.families = families;
    }

    private static ResponseEntity<WithRelated<FamilyResponse>> withETag(
            final Related<Family> family) {
        return ResponseEntity.ok()
                .eTag(Versions.etag(family.value().version()))
                .body(WithRelated.from(family, FamilyResponse::from));
    }

    @Operation(
            summary = "List families",
            description =
                    "In the order they were created, to the millisecond, oldest first unless"
                            + " `order=desc`. In pages.")
    @ApiResponse(responseCode = "200", description = "One page of families")
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    PageWithRelated<FamilyResponse> families(
            final Principal principal,
            @Parameter(
                            description =
                                    "Only families whose partners together have every word"
                                            + " of this text in their names: each word may match"
                                            + " another partner, so `lucía françois` finds the"
                                            + " couple. Children don't count; `member` finds the"
                                            + " families a person is a child in. All names and all"
                                            + " their parts count."
                                            + ListParameters.SEARCH_DESCRIPTION)
                    @RequestParam(name = "q")
                    final @Nullable String search,
            @Parameter(description = "Only families with this person as a partner or child.")
                    @RequestParam
                    final @Nullable String member,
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
                this.families.families(
                        Callers.id(principal),
                        search,
                        member == null ? null : PersonId.parse(member),
                        ListParameters.page(FamilySort.CREATED, order, after, limit)),
                FamilyResponse::from);
    }

    @Operation(summary = "Get a family")
    @ApiResponse(
            responseCode = "200",
            description = "The family",
            headers =
                    @Header(
                            name = HttpHeaders.ETAG,
                            description = "Version of the family",
                            schema = @Schema(type = "string")))
    @ApiResponse(
            responseCode = "404",
            description = "No such family. The problem type is `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(path = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<WithRelated<FamilyResponse>> family(
            final Principal principal, @PathVariable final String id) {
        return withETag(this.families.family(Callers.id(principal), FamilyId.parse(id)));
    }

    @Operation(summary = "Create a family", description = "The partners and children must exist.")
    @ApiResponse(
            responseCode = "201",
            description = "The new family",
            headers = {
                @Header(
                        name = HttpHeaders.LOCATION,
                        description = "Path of the family",
                        schema = @Schema(type = "string")),
                @Header(
                        name = HttpHeaders.ETAG,
                        description = "Version of the family",
                        schema = @Schema(type = "string"))
            })
    @PostMapping(
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<WithRelated<FamilyResponse>> createFamily(
            final Principal principal, @RequestBody final FamilyRequest request) {
        final Related<Family> family =
                this.families.createFamily(Callers.id(principal), request.toContent());
        return ResponseEntity.created(URI.create(BASE + "/" + family.value().id()))
                .eTag(Versions.etag(family.value().version()))
                .body(WithRelated.from(family, FamilyResponse::from));
    }

    @Operation(
            summary = "Replace a family",
            description =
                    "Replaces everything about the family. The partners and children must exist.")
    @ApiResponse(
            responseCode = "200",
            description = "The changed family",
            headers =
                    @Header(
                            name = HttpHeaders.ETAG,
                            description = "New version of the family",
                            schema = @Schema(type = "string")))
    @ApiResponse(
            responseCode = "404",
            description = "No such family. The problem type is `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "412",
            description =
                    "The family changed since it was read. The problem type is"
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
    ResponseEntity<WithRelated<FamilyResponse>> replaceFamily(
            final Principal principal,
            @PathVariable final String id,
            @Parameter(
                            in = ParameterIn.HEADER,
                            name = HttpHeaders.IF_MATCH,
                            description = Versions.IF_MATCH_DESCRIPTION,
                            required = true)
                    @RequestHeader(HttpHeaders.IF_MATCH)
                    final @Nullable String ifMatch,
            @RequestBody final FamilyRequest request) {
        return withETag(
                this.families.replaceFamily(
                        Callers.id(principal),
                        FamilyId.parse(id),
                        Versions.fromIfMatch(ifMatch),
                        request.toContent()));
    }

    @Operation(
            summary = "Delete a family",
            description =
                    "The family's people stay. Events of the family make the deletion fail with"
                            + " 409, which lists them. Send `confirmed=true` to delete it anyway:"
                            + " those events then belong to no family.")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(
            responseCode = "404",
            description = "No such family. The problem type is `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "409",
            description =
                    "Other records refer to the family and the deletion isn't confirmed. The"
                            + " problem type is `urn:dulo:problem:has-links`. Its `links` member"
                            + " lists the references a confirmed deletion removes; `related` summarizes the records they name.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = LinksProblem.class)))
    @ApiResponse(
            responseCode = "412",
            description =
                    "The family changed since it was read. The problem type is"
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
    ResponseEntity<Void> deleteFamily(
            final Principal principal,
            @PathVariable final String id,
            @Parameter(
                            in = ParameterIn.HEADER,
                            name = HttpHeaders.IF_MATCH,
                            description = Versions.IF_MATCH_DESCRIPTION,
                            required = true)
                    @RequestHeader(HttpHeaders.IF_MATCH)
                    final @Nullable String ifMatch,
            @Parameter(description = "Delete it even if other records refer to it.")
                    @RequestParam(defaultValue = "false")
                    final boolean confirmed) {
        this.families.deleteFamily(
                Callers.id(principal),
                FamilyId.parse(id),
                Versions.fromIfMatch(ifMatch),
                confirmed);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Restore a family",
            description =
                    "Brings the family back to the state it had right after a change from its"
                            + " history, as a new change: also a deleted family. A deleted family"
                            + " gets back its events, where those don't belong to another family"
                            + " now."
                            + " Links that can't come back, such as to records that are gone,"
                            + " make it fail with 409, which lists them; send `confirmed=true` to"
                            + " restore without them. Needs edit access, or create access for a"
                            + " deleted family.")
    @ApiResponse(
            responseCode = "200",
            description = "The restored family",
            headers =
                    @Header(
                            name = HttpHeaders.ETAG,
                            description = "New version of the family",
                            schema = @Schema(type = "string")))
    @ApiResponse(
            responseCode = "404",
            description =
                    "The family never existed, or the change isn't its. The problem type is"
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
                    "The family changed since it was read. The problem type is"
                            + " `urn:dulo:problem:concurrent-modification`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "428",
            description =
                    "The family exists and If-Match is missing. The problem type is"
                            + " `urn:dulo:problem:precondition-required`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping(
            path = "/{id}/restore",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<WithRelated<FamilyResponse>> restoreFamily(
            final Principal principal,
            @PathVariable final String id,
            @Parameter(
                            in = ParameterIn.HEADER,
                            name = HttpHeaders.IF_MATCH,
                            description =
                                    "The version you saw, from the ETag. Required while the"
                                            + " family exists; leave it out for a deleted one.")
                    @RequestHeader(HttpHeaders.IF_MATCH)
                    final @Nullable String ifMatch,
            @Parameter(description = "Restore even if some links can't come back.")
                    @RequestParam(defaultValue = "false")
                    final boolean confirmed,
            @RequestBody final RestoreRequest request) {
        return withETag(
                this.families.restoreFamily(
                        Callers.id(principal),
                        FamilyId.parse(id),
                        request.toEventId(),
                        ifMatch == null ? null : Versions.fromIfMatch(ifMatch),
                        confirmed));
    }

    @Operation(
            summary = "Get a family's history",
            description =
                    "Every change to the family, also after it was deleted. In pages, newest first"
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
                    "The family never existed. The problem type is `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(path = "/{id}/history", produces = MediaType.APPLICATION_JSON_VALUE)
    PageResponse<ChangeEventResponse> familyHistory(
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
                this.families.familyHistory(
                        Callers.id(principal),
                        FamilyId.parse(id),
                        HistoryParameters.filter(actor, from, to),
                        ListParameters.page(ChangeSort.TIME, order, after, limit)),
                ChangeEventResponse::from);
    }
}
