package com.stagepost.server.web;

import com.stagepost.api.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every exception from a request into an {@code application/problem+json} answer with a
 * {@code code}. Neither the answer nor the log shows values from the request.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@RestControllerAdvice
class ProblemHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ProblemHandler.class);

	@ExceptionHandler
	ResponseEntity<Object> handleNotSignedIn(AuthenticationException ex, WebRequest request) {
		HttpStatus status = HttpStatus.UNAUTHORIZED;
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, "No valid login");
		return handleExceptionInternal(ex, problem, new HttpHeaders(), status, request);
	}

	@ExceptionHandler
	ResponseEntity<Object> handleNotPermitted(AccessDeniedException ex, WebRequest request) {
		HttpStatus status = HttpStatus.FORBIDDEN;
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, "Not permitted");
		return handleExceptionInternal(ex, problem, new HttpHeaders(), status, request);
	}

	@ExceptionHandler
	ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
		HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, "Unexpected error");
		return handleExceptionInternal(ex, problem, new HttpHeaders(), status, request);
	}

	// Spring's own text for this one repeats the value that was sent.
	@Override
	protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException ex, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status,
				"Wrong type for '" + ex.getPropertyName() + "'");
		return handleExceptionInternal(ex, problem, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		if (status.is5xxServerError()) {
			log.error("Request failed", withoutMessages(ex));
		}
		return super.handleExceptionInternal(ex, body, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers, HttpStatusCode status,
			WebRequest request) {
		if (body instanceof ProblemDetail problem) {
			problem.setProperty("code", codeFor(status));
		}
		return super.createResponseEntity(body, headers, status, request);
	}

	private static ErrorCode codeFor(HttpStatusCode status) {
		if (status.is5xxServerError()) {
			return ErrorCode.INTERNAL_ERROR;
		}
		return switch (status.value()) {
			case 401 -> ErrorCode.NOT_SIGNED_IN;
			case 403 -> ErrorCode.NOT_PERMITTED;
			case 404 -> ErrorCode.NOT_FOUND;
			case 413 -> ErrorCode.DATA_TOO_LARGE;
			default -> ErrorCode.BAD_REQUEST;
		};
	}

	// Exception messages can contain record data, so the log gets only the types and stack traces.
	private static Throwable withoutMessages(Throwable ex) {
		Throwable cause = (ex.getCause() != null) ? withoutMessages(ex.getCause()) : null;
		Throwable copy = new Exception(ex.getClass().getName(), cause);
		copy.setStackTrace(ex.getStackTrace());
		return copy;
	}

}
