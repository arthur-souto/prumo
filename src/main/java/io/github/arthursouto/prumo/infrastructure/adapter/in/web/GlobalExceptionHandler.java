package io.github.arthursouto.prumo.infrastructure.adapter.in.web;

import io.github.arthursouto.prumo.application.exceptions.EvidenceRejectedException;
import io.github.arthursouto.prumo.application.exceptions.EvidenceRejection;
import io.github.arthursouto.prumo.application.exceptions.GithubIntegrationException;
import io.github.arthursouto.prumo.application.exceptions.InvalidAuthorizationCodeException;
import io.github.arthursouto.prumo.application.exceptions.InvalidRefreshTokenException;
import io.github.arthursouto.prumo.application.exceptions.InviteUnavailableException;
import io.github.arthursouto.prumo.application.exceptions.StoryVersionConflictException;
import io.github.arthursouto.prumo.application.exceptions.WrongPasswordException;
import io.github.arthursouto.prumo.domain.exceptions.BusinessRuleException;
import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import io.github.arthursouto.prumo.domain.exceptions.DomainException;
import io.github.arthursouto.prumo.domain.exceptions.ForbiddenException;
import io.github.arthursouto.prumo.domain.exceptions.PermissionDeniedException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.StoryResponse;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Traduz exceções em respostas {@code application/problem+json} (RFC 9457). Falhas de validação trazem a
 * propriedade {@code errors} com campo e mensagem. Falhas inesperadas viram 500 sem expor detalhes internos.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ForbiddenException.class)
    public ProblemDetail handleForbidden(ForbiddenException exception) {
        ProblemDetail problem = withCode(ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, exception.getMessage()), exception);

        if (exception instanceof PermissionDeniedException denied) {
            problem.setProperty("permission", denied.getPermission());
        }

        return problem;
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(GithubIntegrationException.class)
    public ProblemDetail handleGithub(GithubIntegrationException exception) {
        HttpStatus status = switch (exception.getReason()) {
            case RATE_LIMITED -> HttpStatus.TOO_MANY_REQUESTS;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case BRANCH_EXISTS, REPOSITORY_EXISTS -> HttpStatus.CONFLICT;
            case UNAVAILABLE -> HttpStatus.BAD_GATEWAY;
            case NOT_CONFIGURED -> HttpStatus.SERVICE_UNAVAILABLE;
            case MISSING_TOKEN, INVALID_TOKEN, PERMISSION_DENIED -> HttpStatus.UNPROCESSABLE_ENTITY;
        };
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, exception.getMessage());
        problem.setProperty("code", exception.getReason().name());

        return problem;
    }

    @ExceptionHandler(EvidenceRejectedException.class)
    public ProblemDetail handleEvidenceRejected(EvidenceRejectedException exception) {
        HttpStatus status = switch (exception.getReason()) {
            case TOO_LARGE -> HttpStatus.CONTENT_TOO_LARGE;
            case UNSUPPORTED_TYPE -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
        };
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, exception.getMessage());
        problem.setProperty("code", exception.getReason().name());

        return problem;
    }

    @ExceptionHandler(WrongPasswordException.class)
    public ProblemDetail handleWrongPassword(WrongPasswordException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed");
        problem.setProperty("errors", List.of(error("currentPassword", exception.getMessage())));

        return problem;
    }

    @ExceptionHandler(InviteUnavailableException.class)
    public ProblemDetail handleInviteUnavailable(InviteUnavailableException exception) {
        HttpStatus status = switch (exception.getReason()) {
            case EXPIRED, REVOKED, ALREADY_USED -> HttpStatus.CONFLICT;
            case EMAIL_MISMATCH -> HttpStatus.FORBIDDEN;
        };
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, exception.getMessage());
        problem.setProperty("code", exception.getReason().name());

        return problem;
    }

    @ExceptionHandler(InvalidAuthorizationCodeException.class)
    public ProblemDetail handleInvalidAuthorizationCode(InvalidAuthorizationCodeException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, exception.getMessage());
    }

    @ExceptionHandler(InvalidRefreshTokenException.class)
    public ProblemDetail handleInvalidRefreshToken(InvalidRefreshTokenException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, exception.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException exception) {
        LOGGER.warn("Data integrity violation", exception);
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "The request conflicts with existing data");
    }

    /**
     * The edit started from an old version of the story. Besides the code, it answers the story as it is now and the
     * fields that conflict, so the client can show both versions; everything in it is already readable by the caller,
     * who holds EDIT_STORIES on the workspace.
     */
    @ExceptionHandler(StoryVersionConflictException.class)
    public ProblemDetail handleStoryVersionConflict(StoryVersionConflictException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
        problem.setProperty("code", StoryVersionConflictException.CODE);
        problem.setProperty("currentVersion", exception.getCurrent().getVersion());
        problem.setProperty("current", StoryResponse.from(exception.getCurrent()));
        problem.setProperty("conflicts", exception.getConflicts());
        return problem;
    }

    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException exception) {
        return withCode(ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage()), exception);
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ProblemDetail handleBusinessRule(BusinessRuleException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, exception.getMessage());
    }

    @ExceptionHandler(DomainException.class)
    public ProblemDetail handleDomain(DomainException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed");
        problem.setProperty("errors", exception.getConstraintViolations().stream()
                .map(violation -> error(violation.getPropertyPath().toString(), violation.getMessage()))
                .sorted(Comparator.comparing(error -> error.get("field")))
                .toList());

        return problem;
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception exception) {
        LOGGER.error("Unexpected error", exception);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error");
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(exception, body, headers, status, request);

        if (response != null && response.getBody() instanceof ProblemDetail problem) {
            if (exception instanceof BindException bindException) {
                problem.setProperty("errors", fieldErrors(bindException));
            }
            if (exception instanceof HandlerMethodValidationException validationException) {
                problem.setProperty("errors", parameterErrors(validationException));
            }
            if (exception instanceof MaxUploadSizeExceededException) {
                problem.setProperty("code", EvidenceRejection.TOO_LARGE.name());
            }
        }

        return response;
    }

    private static List<Map<String, String>> fieldErrors(BindException exception) {
        return exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error(error.getField(), String.valueOf(error.getDefaultMessage())))
                .sorted(Comparator.comparing(error -> error.get("field")))
                .toList();
    }

    private static List<Map<String, String>> parameterErrors(HandlerMethodValidationException exception) {
        List<Map<String, String>> errors = new ArrayList<>();

        for (ParameterValidationResult result : exception.getValueResults()) {
            String parameter = String.valueOf(result.getMethodParameter().getParameterName());

            result.getResolvableErrors().forEach(error -> errors.add(error(parameter, String.valueOf(error.getDefaultMessage()))));
        }

        for (ParameterErrors result : exception.getBeanResults()) {
            result.getFieldErrors().forEach(error -> errors.add(error(error.getField(), String.valueOf(error.getDefaultMessage()))));
        }

        errors.sort(Comparator.comparing(error -> error.get("field")));

        return errors;
    }

    private static Map<String, String> error(String field, String message) {
        Map<String, String> error = new LinkedHashMap<>();

        error.put("field", field);
        error.put("message", message);

        return error;
    }

    /** Adds the stable {@code code} a domain rule may carry, so clients can tell rules apart without parsing the detail. */
    private static ProblemDetail withCode(ProblemDetail problem, DomainException exception) {
        if (exception.getCode() != null) {
            problem.setProperty("code", exception.getCode());
        }
        return problem;
    }
}
