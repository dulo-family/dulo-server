package com.dulo.adapter.rest.error;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import java.net.URI;

/**
 * The problem types (RFC 9457) the API answers with, each with its HTTP status and title. Clients
 * can switch on the type URIs, so they never change.
 */
public enum ProblemType {
    TREE_NOT_INITIALIZED("tree-not-initialized", HttpStatus.NOT_FOUND, "Tree not initialized"),
    CONCURRENT_MODIFICATION(
            "concurrent-modification", HttpStatus.PRECONDITION_FAILED, "Concurrent modification"),

    UNAUTHORIZED("unauthorized", HttpStatus.UNAUTHORIZED, "Unauthorized"),
    FORBIDDEN("forbidden", HttpStatus.FORBIDDEN, "Forbidden"),
    FEATURE_DISABLED("feature-disabled", HttpStatus.FORBIDDEN, "Feature disabled"),
    ACCOUNT_PENDING("account-pending", HttpStatus.FORBIDDEN, "Account pending approval"),
    ACCOUNT_DISABLED("account-disabled", HttpStatus.FORBIDDEN, "Account disabled"),

    SETUP_REQUIRED("setup-required", HttpStatus.SERVICE_UNAVAILABLE, "Setup required"),
    SETUP_COMPLETED("setup-completed", HttpStatus.CONFLICT, "Setup completed"),
    INVALID_SETUP_TOKEN("invalid-setup-token", HttpStatus.FORBIDDEN, "Invalid setup token"),

    VALIDATION("validation", HttpStatus.BAD_REQUEST, "Invalid request"),
    NOT_FOUND("not-found", HttpStatus.NOT_FOUND, "Not found"),
    PRECONDITION_REQUIRED(
            "precondition-required", HttpStatus.PRECONDITION_REQUIRED, "If-Match required"),
    ROLE_EXISTS("role-exists", HttpStatus.CONFLICT, "Role exists"),
    ROLE_IN_USE("role-in-use", HttpStatus.CONFLICT, "Role in use"),
    USER_ACTIVE("user-active", HttpStatus.CONFLICT, "User active"),
    HAS_LINKS("has-links", HttpStatus.CONFLICT, "Still linked"),
    RESTORE_CONFLICT("restore-conflict", HttpStatus.CONFLICT, "Links can't come back"),
    ;

    private final URI uri;
    private final HttpStatus status;
    private final String title;

    /**
     * @param name the type's name in its URI, {@code urn:dulo:problem:<name>}
     */
    ProblemType(final String name, final HttpStatus status, final String title) {
        this.uri = URI.create("urn:dulo:problem:" + name);
        this.status = status;
        this.title = title;
    }

    public URI uri() {
        return this.uri;
    }

    /** A problem of this type, with its status and title. */
    public ProblemDetail problem(final @Nullable String detail) {
        final ProblemDetail problem = ProblemDetail.forStatusAndDetail(this.status, detail);
        problem.setType(this.uri);
        problem.setTitle(this.title);
        return problem;
    }
}
