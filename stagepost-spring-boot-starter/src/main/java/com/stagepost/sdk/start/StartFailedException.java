package com.stagepost.sdk.start;

import java.util.UUID;

import com.stagepost.api.ErrorCode;

/**
 * A workflow could not be started. With a {@link #code()}, StagePost refused it and nothing was created,
 * except with {@link ErrorCode#INTERNAL_ERROR}. With that or without a code, the instance may or may not exist.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class StartFailedException extends RuntimeException {

	private final transient ErrorCode code;

	private final transient UUID openInstanceId;

	public StartFailedException(String message, ErrorCode code, UUID openInstanceId, Throwable cause) {
		super(message, cause);
		this.code = code;
		this.openInstanceId = openInstanceId;
	}

	/** Why StagePost refused it, or null if it gave no answer or a code this SDK does not know. */
	public ErrorCode code() {
		return this.code;
	}

	/** With {@link ErrorCode#OPEN_INSTANCE_EXISTS}: the instance the record is already in. Otherwise null. */
	public UUID openInstanceId() {
		return this.openInstanceId;
	}

}
