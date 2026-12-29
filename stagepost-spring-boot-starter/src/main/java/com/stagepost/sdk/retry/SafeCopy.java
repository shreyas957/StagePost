package com.stagepost.sdk.retry;

/**
 * Exceptions for the log. Their messages can contain record data, so a copy keeps only the types and the
 * stack traces.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public final class SafeCopy {

	private static final int MAX_CAUSES = 20;

	private SafeCopy() {
	}

	public static Throwable of(Throwable ex) {
		return copy(ex, MAX_CAUSES);
	}

	private static Throwable copy(Throwable ex, int causesLeft) {
		Throwable cause = (ex.getCause() != null && causesLeft > 0) ? copy(ex.getCause(), causesLeft - 1) : null;
		Throwable copy = new Exception(ex.getClass().getName(), cause);
		copy.setStackTrace(ex.getStackTrace());
		return copy;
	}

}
