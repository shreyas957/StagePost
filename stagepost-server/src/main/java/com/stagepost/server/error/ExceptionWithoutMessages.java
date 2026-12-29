package com.stagepost.server.error;

/**
 * Exception messages can contain record data, so the log gets only the types and stack traces.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public final class ExceptionWithoutMessages extends Exception {

	private ExceptionWithoutMessages(String type, Throwable cause) {
		super(type, cause);
	}

	public static Throwable of(Throwable ex) {
		Throwable cause = (ex.getCause() != null) ? of(ex.getCause()) : null;
		Throwable copy = new ExceptionWithoutMessages(ex.getClass().getName(), cause);
		copy.setStackTrace(ex.getStackTrace());
		return copy;
	}

}
