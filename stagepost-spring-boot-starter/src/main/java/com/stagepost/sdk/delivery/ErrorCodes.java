package com.stagepost.sdk.delivery;

import java.util.Locale;

/**
 * Short codes for a failed delivery. Never made from an exception's message, which can contain customer
 * data.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
final class ErrorCodes {

	/** There is no {@code @OnDelivered} method for the workflow. */
	static final String NO_HANDLER = "NO_HANDLER";

	/** The record does not fit the team's class. */
	static final String BAD_DATA = "BAD_DATA";

	private static final int MAX_LENGTH = 64;

	private ErrorCodes() {
	}

	/** The type's name as a code: {@code QueryTimeoutException} becomes {@code QUERY_TIMEOUT}. */
	static String of(Throwable ex) {
		String code = ex.getClass()
			.getSimpleName()
			.replaceFirst("(?<=.)Exception$", "")
			.replaceAll("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])", "_")
			.toUpperCase(Locale.ROOT)
			.replaceAll("[^A-Z0-9_]", "_");
		if (code.isEmpty()) {
			return "ERROR";
		}
		return code.substring(0, Math.min(code.length(), MAX_LENGTH));
	}

}
