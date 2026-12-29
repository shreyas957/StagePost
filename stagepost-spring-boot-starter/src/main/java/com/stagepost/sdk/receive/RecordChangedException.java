package com.stagepost.sdk.receive;

/**
 * Thrown by an {@link OnDelivered} method when the existing record is no longer the version the workflow
 * started from. The delivery ends as {@code CONFLICT}, is not tried again, and nothing is saved.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class RecordChangedException extends RuntimeException {

	public RecordChangedException() {
		super("The record has changed since the workflow started");
	}

	public RecordChangedException(String message) {
		super(message);
	}

}
