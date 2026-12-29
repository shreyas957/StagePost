package com.stagepost.api;

/**
 * The {@code code} field of every {@code application/problem+json} error answer.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public enum ErrorCode {

	/** 400: broken JSON or a missing header. Also other requests the server cannot handle, such as 405 and 415. */
	BAD_REQUEST,

	/** 401: no valid login. */
	NOT_SIGNED_IN,

	/** 403: the caller may not do this, such as publishing without the admin role. */
	NOT_PERMITTED,

	/** 403: the person does not hold the state's role. */
	ROLE_MISSING,

	/** 403: the {@code notBy} rule stops this person. */
	NOT_ALLOWED_HERE,

	/** 404: unknown address or instance, or an instance the caller may not see. */
	NOT_FOUND,

	/** 404: no published workflow with that name for this client. */
	WORKFLOW_NOT_FOUND,

	/** 409: the record is already in a workflow. */
	OPEN_INSTANCE_EXISTS,

	/** 409: the record has moved since the page was opened. */
	STALE_VIEW,

	/** 409: the person has already acted in this visit. */
	ALREADY_ACTED,

	/** 409: the request is not allowed in the instance's status. */
	INVALID_STATUS,

	/** 409: the same idempotency key was sent with different content. */
	IDEMPOTENCY_KEY_REUSED,

	/** 413: the record is over the size limit. */
	DATA_TOO_LARGE,

	/** 422: the current state has no such action. */
	UNKNOWN_ACTION,

	/** 422: a field is missing, has the wrong type or cannot be edited here. */
	INVALID_DATA,

	/** 422: a condition could not run. */
	CONDITION_FAILED,

	/** 422: a workflow draft failed its checks. */
	INVALID_WORKFLOW,

	/** 422: publishing without a reason although there are warnings. */
	WARNINGS_NOT_ACCEPTED,

	/** 500: a fault in the server. */
	INTERNAL_ERROR

}
