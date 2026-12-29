package com.stagepost.server.error;

import java.util.Map;

import com.stagepost.api.ErrorCode;

/**
 * A request that StagePost does not allow. The detail is shown to the caller, so it may name fields but
 * never contain their values.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class RequestRefusedException extends RuntimeException {

	private final ErrorCode code;

	private final Map<String, Object> properties;

	public RequestRefusedException(ErrorCode code, String detail) {
		this(code, detail, Map.of());
	}

	/** @param properties extra fields for the error answer */
	public RequestRefusedException(ErrorCode code, String detail, Map<String, Object> properties) {
		super(detail);
		this.code = code;
		this.properties = Map.copyOf(properties);
	}

	/** The same answer for an unknown instance and one the caller may not see. */
	public static RequestRefusedException notFound() {
		return new RequestRefusedException(ErrorCode.NOT_FOUND, "Unknown, or you may not see it");
	}

	public ErrorCode code() {
		return code;
	}

	public Map<String, Object> properties() {
		return properties;
	}

}
