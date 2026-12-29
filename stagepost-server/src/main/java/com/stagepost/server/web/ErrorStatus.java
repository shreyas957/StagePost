package com.stagepost.server.web;

import com.stagepost.api.ErrorCode;

import org.springframework.http.HttpStatus;

/**
 * The HTTP status of each error code.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public final class ErrorStatus {

	private ErrorStatus() {
	}

	public static HttpStatus of(ErrorCode code) {
		return switch (code) {
			case BAD_REQUEST -> HttpStatus.BAD_REQUEST;
			case NOT_SIGNED_IN -> HttpStatus.UNAUTHORIZED;
			case NOT_PERMITTED, ROLE_MISSING, NOT_ALLOWED_HERE -> HttpStatus.FORBIDDEN;
			case NOT_FOUND, WORKFLOW_NOT_FOUND -> HttpStatus.NOT_FOUND;
			case OPEN_INSTANCE_EXISTS, STALE_VIEW, ALREADY_ACTED, INVALID_STATUS, IDEMPOTENCY_KEY_REUSED ->
				HttpStatus.CONFLICT;
			case DATA_TOO_LARGE -> HttpStatus.CONTENT_TOO_LARGE;
			case UNKNOWN_ACTION, INVALID_DATA, CONDITION_FAILED, INVALID_WORKFLOW, WARNINGS_NOT_ACCEPTED ->
				HttpStatus.UNPROCESSABLE_CONTENT;
			case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
		};
	}

}
