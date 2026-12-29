package com.stagepost.sdk.listener;

/**
 * An event could not be handled now, for example because the database is down. It comes again.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class EventNotHandledException extends RuntimeException {

	EventNotHandledException(Throwable cause) {
		super("The event could not be handled now and will come again", cause);
	}

}
