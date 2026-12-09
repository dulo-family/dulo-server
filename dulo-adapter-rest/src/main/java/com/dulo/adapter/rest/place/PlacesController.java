package com.dulo.adapter.rest.place;

import com.dulo.adapter.rest.audit.HistoryPageResponse;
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
import com.dulo.core.place.port.in.ManagePlacesUseCase;
import com.dulo.core.related.port.in.Related;
import com.dulo.domain.audit.ChangeSort;
import com.dulo.domain.place.Place;
import com.dulo.domain.place.PlaceId;
import com.dulo.domain.place.PlaceSort;
import com.dulo.domain.place.PlaceType;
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
import java.util.List;
import java.util.Optional;

@Tag(
        name = "Places",
        description =
                "Places where things happened, nested in larger places. Needs the places feature:"
                        + " view to read, create, edit and delete to change.")
@RestController
@RequestMapping("/api/v1/places")
@SecurityRequirement(name = SecuritySchemes.OAUTH2)
@ApiResponse(
        responseCode = "400",
        description =
                "An invalid id, body, order, search, cursor or limit, or a cursor from"
                        + " another order. The problem type is"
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
class PlacesController {

    private static final String BASE = "/api/v1/places";

    private final ManagePlacesUseCase places;

    PlacesController(final ManagePlacesUseCase places) {
        this.places = places;
    }

    private static ResponseEntity<WithRelated<PlaceResponse>> withETag(final Related<Place> place) {
        return ResponseEntity.ok()
                .eTag(Versions.etag(place.value().version()))
                .body(WithRelated.from(place, PlaceResponse::from));
    }

    @Operation(
            summary = "List places",
            description =
                    "Sorted by name, in pages. Accents don't count, and Cyrillic names come after"
                            + " Latin ones.")
    @ApiResponse(responseCode = "200", description = "One page of places")
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    PageWithRelated<PlaceResponse> places(
            final Principal principal,
            @Parameter(
                            description =
                                    "Only places whose name contains every word of this text."
                                            + ListParameters.SEARCH_DESCRIPTION)
                    @RequestParam(name = "q")
                    final @Nullable String search,
            @Parameter(
                            description =
                                    "Only the places that lie directly in this place, such as"
                                            + " the towns of a county, without the places in"
                                            + " those towns.")
                    @RequestParam
                    final @Nullable String enclosedBy,
            @Parameter(
                            description =
                                    "Only places of these types; repeat it for several, such as"
                                            + " `type=county&type=region`. Leave it out for all.")
                    @KeysOf(PlaceType.class)
                    @RequestParam(name = "type", required = false)
                    final @Nullable List<String> types,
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
                this.places.places(
                        Callers.id(principal),
                        search,
                        enclosedBy == null ? null : PlaceId.parse(enclosedBy),
                        PlaceTypes.parse(Optional.ofNullable(types).orElse(List.of())),
                        ListParameters.page(PlaceSort.NAME, order, after, limit)),
                PlaceResponse::from);
    }

    @Operation(summary = "Get a place")
    @ApiResponse(
            responseCode = "200",
            description = "The place",
            headers =
                    @Header(
                            name = HttpHeaders.ETAG,
                            description = "Version of the place",
                            schema = @Schema(type = "string")))
    @ApiResponse(
            responseCode = "404",
            description = "No such place. The problem type is `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(path = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<WithRelated<PlaceResponse>> place(
            final Principal principal, @PathVariable final String id) {
        return withETag(this.places.place(Callers.id(principal), PlaceId.parse(id)));
    }

    @Operation(summary = "Create a place", description = "The enclosing place, if any, must exist.")
    @ApiResponse(
            responseCode = "201",
            description = "The new place",
            headers = {
                @Header(
                        name = HttpHeaders.LOCATION,
                        description = "Path of the place",
                        schema = @Schema(type = "string")),
                @Header(
                        name = HttpHeaders.ETAG,
                        description = "Version of the place",
                        schema = @Schema(type = "string"))
            })
    @PostMapping(
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<WithRelated<PlaceResponse>> createPlace(
            final Principal principal, @RequestBody final PlaceRequest request) {
        final Related<Place> place =
                this.places.createPlace(Callers.id(principal), request.toContent());
        return ResponseEntity.created(URI.create(BASE + "/" + place.value().id()))
                .eTag(Versions.etag(place.value().version()))
                .body(WithRelated.from(place, PlaceResponse::from));
    }

    @Operation(
            summary = "Replace a place",
            description =
                    "Replaces everything about the place: values left out are removed. The"
                            + " enclosing place must exist, and a place can't lie in itself,"
                            + " not even through other places.")
    @ApiResponse(
            responseCode = "200",
            description = "The changed place",
            headers =
                    @Header(
                            name = HttpHeaders.ETAG,
                            description = "New version of the place",
                            schema = @Schema(type = "string")))
    @ApiResponse(
            responseCode = "404",
            description = "No such place. The problem type is `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "412",
            description =
                    "The place changed since it was read. The problem type is"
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
    ResponseEntity<WithRelated<PlaceResponse>> replacePlace(
            final Principal principal,
            @PathVariable final String id,
            @Parameter(
                            in = ParameterIn.HEADER,
                            name = HttpHeaders.IF_MATCH,
                            description = Versions.IF_MATCH_DESCRIPTION,
                            required = true)
                    @RequestHeader(HttpHeaders.IF_MATCH)
                    final @Nullable String ifMatch,
            @RequestBody final PlaceRequest request) {
        return withETag(
                this.places.replacePlace(
                        Callers.id(principal),
                        PlaceId.parse(id),
                        Versions.fromIfMatch(ifMatch),
                        request.toContent()));
    }

    @Operation(
            summary = "Delete a place",
            description =
                    "Places that lie in it and events there make the deletion fail with 409, which"
                            + " lists them. Send `confirmed=true` to delete it anyway: those"
                            + " places then lie nowhere, and those events have no place.")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(
            responseCode = "404",
            description = "No such place. The problem type is `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "409",
            description =
                    "Other records refer to the place and the deletion isn't confirmed. The"
                            + " problem type is `urn:dulo:problem:has-links`. Its `links` member"
                            + " lists the references a confirmed deletion removes; `related` summarizes the records they name.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = LinksProblem.class)))
    @ApiResponse(
            responseCode = "412",
            description =
                    "The place changed since it was read. The problem type is"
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
    ResponseEntity<Void> deletePlace(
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
        this.places.deletePlace(
                Callers.id(principal), PlaceId.parse(id), Versions.fromIfMatch(ifMatch), confirmed);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Restore a place",
            description =
                    "Brings the place back to the state it had right after a change from its"
                            + " history, as a new change: also a deleted place. A deleted place"
                            + " gets back the places that lay in it and the events there, where"
                            + " those don't lie or happen elsewhere now."
                            + " Links that can't come back, such as to records that are gone,"
                            + " make it fail with 409, which lists them; send `confirmed=true` to"
                            + " restore without them. Needs edit access, or create access for a"
                            + " deleted place.")
    @ApiResponse(
            responseCode = "200",
            description = "The restored place",
            headers =
                    @Header(
                            name = HttpHeaders.ETAG,
                            description = "New version of the place",
                            schema = @Schema(type = "string")))
    @ApiResponse(
            responseCode = "404",
            description =
                    "The place never existed, or the change isn't its. The problem type is"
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
                    "The place changed since it was read. The problem type is"
                            + " `urn:dulo:problem:concurrent-modification`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "428",
            description =
                    "The place exists and If-Match is missing. The problem type is"
                            + " `urn:dulo:problem:precondition-required`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping(
            path = "/{id}/restore",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<WithRelated<PlaceResponse>> restorePlace(
            final Principal principal,
            @PathVariable final String id,
            @Parameter(
                            in = ParameterIn.HEADER,
                            name = HttpHeaders.IF_MATCH,
                            description =
                                    "The version you saw, from the ETag. Required while the"
                                            + " place exists; leave it out for a deleted one.")
                    @RequestHeader(HttpHeaders.IF_MATCH)
                    final @Nullable String ifMatch,
            @Parameter(description = "Restore even if some links can't come back.")
                    @RequestParam(defaultValue = "false")
                    final boolean confirmed,
            @RequestBody final RestoreRequest request) {
        return withETag(
                this.places.restorePlace(
                        Callers.id(principal),
                        PlaceId.parse(id),
                        request.toEventId(),
                        ifMatch == null ? null : Versions.fromIfMatch(ifMatch),
                        confirmed));
    }

    @Operation(
            summary = "Get a place's history",
            description =
                    "Every change to the place, also after it was deleted. In pages, newest first"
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
                    "The place never existed. The problem type is `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(path = "/{id}/history", produces = MediaType.APPLICATION_JSON_VALUE)
    HistoryPageResponse placeHistory(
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
        return HistoryPageResponse.from(
                this.places.placeHistory(
                        Callers.id(principal),
                        PlaceId.parse(id),
                        HistoryParameters.filter(actor, from, to),
                        ListParameters.page(ChangeSort.TIME, order, after, limit)));
    }
}
