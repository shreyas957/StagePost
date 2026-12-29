package com.stagepost.api.event;

/**
 * Names of a calling service's two topics.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public final class Topics {

	public static final String EVENTS_PREFIX = "workflow.events.";

	public static final String ACKS_PREFIX = "workflow.acks.";

	private Topics() {
	}

	/** From the server to the calling service. */
	public static String events(String clientKey) {
		return EVENTS_PREFIX + clientKey;
	}

	/** From the calling service to the server. */
	public static String acks(String clientKey) {
		return ACKS_PREFIX + clientKey;
	}

}
