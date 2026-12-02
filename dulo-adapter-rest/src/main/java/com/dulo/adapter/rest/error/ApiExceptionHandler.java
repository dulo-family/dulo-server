package com.dulo.adapter.rest.error;

import com.dulo.adapter.rest.audit.ChangeEventResponse;
import com.dulo.core.access.port.in.RoleExistsException;
import com.dulo.core.access.port.in.RoleInUseException;
import com.dulo.core.access.port.in.UserActiveException;
import com.dulo.core.setup.port.in.InvalidSetupTokenException;
import com.dulo.core.setup.port.in.SetupCompletedException;
import com.dulo.core.shared.port.in.HasLinksException;
import com.dulo.core.shared.port.in.RestoreConflictException;
import com.dulo.core.shared.port.in.VersionRequiredException;
import com.dulo.domain.access.AccessDeniedException;
import com.dulo.domain.shared.ConcurrentModificationException;
import com.dulo.domain.shared.NotFoundException;
import com.dulo.domain.user.UserId;

import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Maps exceptions to RFC 9457 problem details. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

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
    ProblemDetail roleExists(final RoleExistsException e) {
        return ProblemType.ROLE_EXISTS.problem(e.getMessage());
    }

    /** Says what uses the role, so an administrator can free it. */
    @ExceptionHandler
    ProblemDetail roleInUse(final RoleInUseException e) {
        final ProblemDetail problem = ProblemType.ROLE_IN_USE.problem(e.getMessage());
        problem.setProperty("users", e.users().stream().map(UserId::toString).toList());
        problem.setProperty("identityProviders", e.identityProviders());
        return problem;
    }

    @ExceptionHandler
    ProblemDetail userActive(final UserActiveException e) {
        return ProblemType.USER_ACTIVE.problem(e.getMessage());
    }

    /** Lists the links, so the client can warn about what a confirmed restore leaves out. */
    @ExceptionHandler
    ProblemDetail restoreConflict(final RestoreConflictException e) {
        final ProblemDetail problem = ProblemType.RESTORE_CONFLICT.problem(e.getMessage());
        problem.setProperty(
                "links", e.links().stream().map(ChangeEventResponse.LinkResponse::from).toList());
        return problem;
    }

    @ExceptionHandler
    ProblemDetail versionRequired(final VersionRequiredException e) {
        return ProblemType.PRECONDITION_REQUIRED.problem(e.getMessage());
    }

    /** Lists the references, so the client can warn about what a confirmed deletion removes. */
    @ExceptionHandler
    ProblemDetail hasLinks(final HasLinksException e) {
        final ProblemDetail problem = ProblemType.HAS_LINKS.problem(e.getMessage());
        problem.setProperty(
                "links", e.links().stream().map(ChangeEventResponse.LinkResponse::from).toList());
        return problem;
    }
}
