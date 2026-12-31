package org.poc.newsfeed.post.adapter.in.web;

import org.poc.newsfeed.post.domain.FollowLimitException;
import org.poc.newsfeed.post.domain.InvalidInputException;
import org.poc.newsfeed.post.domain.UnknownUserException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Every error is a problem detail with fixed text. Spring's own texts repeat paths, values and content types. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(InvalidInputException.class)
    ProblemDetail invalid(final InvalidInputException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(UnknownUserException.class)
    ProblemDetail unknownUser(final UnknownUserException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(FollowLimitException.class)
    ProblemDetail followLimit(final FollowLimitException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(final Exception e) {
        LOG.error("Request failed", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(final Exception ex, final Object body,
            final HttpHeaders headers, final HttpStatusCode status, final WebRequest request) {
        return super.handleExceptionInternal(ex, ProblemDetail.forStatusAndDetail(status, detail(ex, status)),
                headers, status, request);
    }

    private static String detail(final Exception ex, final HttpStatusCode status) {
        return switch (ex) {
            // @NotNull is the only constraint on requests; the domain checks the rest
            case final MethodArgumentNotValidException e when e.getFieldError() != null ->
                    e.getFieldError().getField() + " must be present";
            case final MethodArgumentTypeMismatchException e -> e.getName() + " must be a valid number";
            case final HttpMessageNotReadableException _ -> "The request body is not valid JSON for this request";
            default -> status.value() == HttpStatus.NOT_FOUND.value() ? "Not found"
                    : HttpStatus.valueOf(status.value()).getReasonPhrase();
        };
    }
}
