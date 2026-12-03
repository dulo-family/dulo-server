package com.dulo.adapter.rest.admin;

import com.dulo.adapter.rest.caller.Callers;
import com.dulo.adapter.rest.openapi.SecuritySchemes;
import com.dulo.adapter.rest.paging.PageResponse;
import com.dulo.adapter.rest.version.Versions;
import com.dulo.core.access.port.in.ManageUsersUseCase;
import com.dulo.core.access.port.in.ManageUsersUseCase.UserFilter;
import com.dulo.domain.access.AccessLevel;
import com.dulo.domain.shared.SortOrder;
import com.dulo.domain.user.User;
import com.dulo.domain.user.UserId;
import com.dulo.domain.user.UserSort;
import com.dulo.domain.user.UserStatus;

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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.Optional;
import java.util.function.Function;

@Tag(
        name = "Users",
        description =
                "Administration of the users: approve, disable, assign roles, delete. Needs the"
                        + " administration feature: view to read, edit to change, delete to"
                        + " delete.")
@RestController
@RequestMapping("/api/v1/admin/users")
@SecurityRequirement(name = SecuritySchemes.OAUTH2)
@ApiResponse(
        responseCode = "403",
        description =
                "The caller may not do this. The problem type is"
                        + " `urn:dulo:problem:forbidden`, or says why the account is not active.",
        content =
                @Content(
                        mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                        schema = @Schema(implementation = ProblemDetail.class)))
class AdminUserController {

    private final ManageUsersUseCase users;

    AdminUserController(final ManageUsersUseCase users) {
        this.users = users;
    }

    private static ResponseEntity<AdminUserResponse> withETag(final User user) {
        return ResponseEntity.ok()
                .eTag(Versions.etag(user.version()))
                .body(AdminUserResponse.from(user));
    }

    /** The value for a key; null for a missing or empty one, which doesn't filter. */
    private static <T> @Nullable T parse(
            final @Nullable String key,
            final String name,
            final Function<String, Optional<T>> fromKey) {
        return Optional.ofNullable(key)
                .filter(k -> !k.isEmpty())
                .map(k -> known(k, name, fromKey))
                .orElse(null);
    }

    /** The value for a key, which must be known. */
    private static <T> T known(
            final String key, final String name, final Function<String, Optional<T>> fromKey) {
        return fromKey.apply(key)
                .orElseThrow(
                        () -> new IllegalArgumentException("Unknown %s '%s'".formatted(name, key)));
    }

    @Operation(
            summary = "List the users",
            description =
                    "In pages, sorted, with how many users match per status. Empty parameters"
                            + " don't filter.")
    @ApiResponse(responseCode = "200", description = "One page of users")
    @ApiResponse(
            responseCode = "400",
            description =
                    "An unknown level, status, sort or order, a search longer than 100"
                            + " characters, an invalid limit, or a cursor that is invalid or comes"
                            + " from another sort or order. The problem type is"
                            + " `urn:dulo:problem:validation`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    UserPageResponse users(
            final Principal principal,
            @Parameter(
                            description =
                                    "Only users whose display name or email contains every word,"
                                            + " ignoring case and accents, and matching across"
                                            + " Cyrillic and Latin letters: `ivan` finds `Иван` and"
                                            + " `Iván`.")
                    @RequestParam(required = false)
                    final @Nullable String q,
            @Parameter(
                            description =
                                    "Only users with this level: the highest of their roles, from"
                                            + " the provider and assigned by hand, or `none`.",
                            schema =
                                    @Schema(
                                            allowableValues = {
                                                "none",
                                                "viewer",
                                                "contributor",
                                                "editor",
                                                "admin"
                                            }))
                    @RequestParam(required = false)
                    final @Nullable String level,
            @Parameter(description = "Only users who sign in with this identity provider.")
                    @RequestParam(required = false)
                    final @Nullable String provider,
            @Parameter(
                            description = "Only users with this status.",
                            schema = @Schema(allowableValues = {"pending", "active", "disabled"}))
                    @RequestParam(required = false)
                    final @Nullable String status,
            @Parameter(
                            description =
                                    "What to sort by: when the users first or last signed in, or"
                                            + " the display name (the email without one). Users"
                                            + " with the same value are sorted by when they first"
                                            + " signed in, in the same order.",
                            schema =
                                    @Schema(
                                            allowableValues = {
                                                "first-sign-in",
                                                "name",
                                                "last-sign-in"
                                            }))
                    @RequestParam(defaultValue = "first-sign-in")
                    final String sort,
            @Parameter(
                            description = "`asc`: A to Z, oldest first; `desc`: the other way.",
                            schema = @Schema(allowableValues = {"asc", "desc"}))
                    @RequestParam(defaultValue = "asc")
                    final String order,
            @Parameter(
                            description =
                                    PageResponse.AFTER_DESCRIPTION
                                            + " It must come from the same sort and order.")
                    @RequestParam(required = false)
                    final @Nullable String after,
            @Parameter(description = PageResponse.LIMIT_DESCRIPTION)
                    @RequestParam(defaultValue = PageResponse.DEFAULT_LIMIT)
                    final int limit) {
        final UserFilter filter =
                new UserFilter(
                        q,
                        parse(level, "level", AccessLevel::fromKey),
                        Optional.ofNullable(provider).filter(p -> !p.isEmpty()).orElse(null),
                        parse(status, "status", UserStatus::fromKey));
        return UserPageResponse.from(
                this.users.users(
                        Callers.id(principal),
                        filter,
                        known(sort, "sort", UserSort::fromKey),
                        known(order, "order", SortOrder::fromKey),
                        after,
                        limit));
    }

    @Operation(summary = "Get a user")
    @ApiResponse(
            responseCode = "200",
            description = "The user",
            headers =
                    @Header(
                            name = HttpHeaders.ETAG,
                            description = "Version of the user",
                            schema = @Schema(type = "string")))
    @ApiResponse(
            responseCode = "404",
            description = "No such user. The problem type is `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(path = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<AdminUserResponse> user(
            final Principal principal, @PathVariable final String id) {
        return withETag(this.users.user(Callers.id(principal), UserId.parse(id)));
    }

    @Operation(
            summary = "Change a user",
            description =
                    "Approves, disables or reactivates the user, or replaces the roles an"
                            + " administrator assigned. Nobody can change their own status or the"
                            + " root user's.")
    @ApiResponse(
            responseCode = "200",
            description = "The changed user",
            headers =
                    @Header(
                            name = HttpHeaders.ETAG,
                            description = "New version of the user",
                            schema = @Schema(type = "string")))
    @ApiResponse(
            responseCode = "400",
            description =
                    "Invalid change, e.g. an unknown role. The problem type is `urn:dulo:problem:validation`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "404",
            description = "No such user. The problem type is `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "412",
            description =
                    "The user changed since it was read. The problem type is `urn:dulo:problem:concurrent-modification`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "428",
            description =
                    "If-Match is missing. The problem type is `urn:dulo:problem:precondition-required`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @PatchMapping(
            path = "/{id}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<AdminUserResponse> updateUser(
            final Principal principal,
            @PathVariable final String id,
            @Parameter(
                            in = ParameterIn.HEADER,
                            name = HttpHeaders.IF_MATCH,
                            description = Versions.IF_MATCH_DESCRIPTION,
                            required = true)
                    @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
                    final @Nullable String ifMatch,
            @RequestBody final UserChangeRequest request) {
        return withETag(
                this.users.updateUser(
                        Callers.id(principal),
                        UserId.parse(id),
                        Versions.fromIfMatch(ifMatch),
                        request.toChange()));
    }

    @Operation(
            summary = "Delete a user",
            description =
                    "Deletes a user who waits for approval or is disabled, with their roles, and"
                            + " ends their sign-ins, so their refresh tokens stop working. An"
                            + " active user must be disabled first. Nobody can delete themselves or"
                            + " the root user. The change history keeps the user's earlier changes"
                            + " and records the deletion. If the person signs in again, they get a"
                            + " new account.")
    @ApiResponse(responseCode = "204", description = "The user is deleted")
    @ApiResponse(
            responseCode = "400",
            description =
                    "The caller themselves or the root user. The problem type is `urn:dulo:problem:validation`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "404",
            description = "No such user. The problem type is `urn:dulo:problem:not-found`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "409",
            description =
                    "The user is active; disable them first. The problem type is `urn:dulo:problem:user-active`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "412",
            description =
                    "The user changed since it was read. The problem type is `urn:dulo:problem:concurrent-modification`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "428",
            description =
                    "If-Match is missing. The problem type is `urn:dulo:problem:precondition-required`.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @DeleteMapping(path = "/{id}")
    ResponseEntity<Void> deleteUser(
            final Principal principal,
            @PathVariable final String id,
            @Parameter(
                            in = ParameterIn.HEADER,
                            name = HttpHeaders.IF_MATCH,
                            description = Versions.IF_MATCH_DESCRIPTION,
                            required = true)
                    @RequestHeader(name = HttpHeaders.IF_MATCH, required = false)
                    final @Nullable String ifMatch) {
        this.users.deleteUser(
                Callers.id(principal), UserId.parse(id), Versions.fromIfMatch(ifMatch));
        return ResponseEntity.noContent().build();
    }
}
