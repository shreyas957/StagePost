package com.stagepost.sdk.retry;

/**
 * The application is stopping. The event stays unread in Kafka and comes again after the restart.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class StoppingException extends RuntimeException {

	public StoppingException() {
		super("The application is stopping");
	}

}
