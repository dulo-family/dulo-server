package com.dulo.adapter.rest.error;

import com.dulo.adapter.rest.audit.ChangeEventResponse;
import com.dulo.adapter.rest.related.RelatedResponse;
import com.dulo.core.access.port.in.UserActiveException;
import com.dulo.core.related.port.in.RelatedRecords;
import com.dulo.core.setup.port.in.InvalidSetupTokenException;
import com.dulo.core.setup.port.in.SetupCompletedException;
import com.dulo.core.shared.port.in.HasLinksException;
import com.dulo.core.shared.port.in.RestoreConflictException;
import com.dulo.core.shared.port.in.VersionRequiredException;
import com.dulo.domain.access.AccessDeniedException;
import com.dulo.domain.audit.Link;
import com.dulo.domain.shared.ConcurrentModificationException;
import com.dulo.domain.shared.NotFoundException;

import org.jspecify.annotations.Nullable;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.List;

/** Maps exceptions to RFC 9457 problem details. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    /** A problem with the links, and the summaries of the records they name. */
    private static ProblemDetail linksProblem(
            final ProblemType type,
            final @Nullable String detail,
            final List<Link> links,
            final RelatedRecords related) {
        final ProblemDetail problem = type.problem(detail);
        problem.setProperty(
                LinksProblem.LINKS,
                links.stream().map(ChangeEventResponse.LinkResponse::from).toList());
        problem.setProperty(LinksProblem.RELATED, RelatedResponse.from(related));
        return problem;
    }

    @ExceptionHandler
    ProblemDetail treeNotInitialized(final TreeNotInitializedException e) {
        return ProblemType.TREE_NOT_INITIALIZED.problem(e.getMessage());
    }

    /** A token for a user who no longer exists is as good as no token. */
    @ExceptionHandler
    ProblemDetail accessDenied(final AccessDeniedException e) {
        return switch (e.reason()) {
            case UNKNOWN_USER -> ProblemType.UNAUTHORIZED.problem(e.getMessage());
            case NOT_PERMITTED -> ProblemType.FORBIDDEN.problem(e.getMessage());
            case FEATURE_DISABLED -> ProblemType.FEATURE_DISABLED.problem(e.getMessage());
            case ACCOUNT_PENDING -> ProblemType.ACCOUNT_PENDING.problem(e.getMessage());
            case ACCOUNT_DISABLED -> ProblemType.ACCOUNT_DISABLED.problem(e.getMessage());
        };
    }

    @ExceptionHandler
    ProblemDetail setupRequired(final SetupRequiredException e) {
        return ProblemType.SETUP_REQUIRED.problem(e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail setupCompleted(final SetupCompletedException e) {
        return ProblemType.SETUP_COMPLETED.problem(e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail invalidSetupToken(final InvalidSetupTokenException e) {
        return ProblemType.INVALID_SETUP_TOKEN.problem(e.getMessage());
    }

    /** The domain checks values with {@link IllegalArgumentException}s that say what's wrong. */
    @ExceptionHandler
    ProblemDetail invalid(final IllegalArgumentException e) {
        return ProblemType.VALIDATION.problem(e.getMessage());
    }

    /** The If-Match version is outdated: someone changed the resource since it was read. */
    @ExceptionHandler
    ProblemDetail concurrentModification(final ConcurrentModificationException e) {
        return ProblemType.CONCURRENT_MODIFICATION.problem(e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail preconditionRequired(final PreconditionRequiredException e) {
        return ProblemType.PRECONDITION_REQUIRED.problem(e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail notFound(final NotFoundException e) {
        return ProblemType.NOT_FOUND.problem(e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail userActive(final UserActiveException e) {
        return ProblemType.USER_ACTIVE.problem(e.getMessage());
    }

    /** Lists the links, so the client can warn about what a confirmed restore leaves out. */
    @ExceptionHandler
    ProblemDetail restoreConflict(final RestoreConflictException e) {
        return linksProblem(ProblemType.RESTORE_CONFLICT, e.getMessage(), e.links(), e.related());
    }

    @ExceptionHandler
    ProblemDetail versionRequired(final VersionRequiredException e) {
        return ProblemType.PRECONDITION_REQUIRED.problem(e.getMessage());
    }

    /** Lists the references, so the client can warn about what a confirmed deletion removes. */
    @ExceptionHandler
    ProblemDetail hasLinks(final HasLinksException e) {
        return linksProblem(ProblemType.HAS_LINKS, e.getMessage(), e.links(), e.related());
    }
}
