package com.stagepost.api.event;

/**
 * The {@code type} field of a {@link WorkflowEvent}.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public enum EventType {

	/** The record reached an end state with {@code deliver: true}. */
	DELIVER,

	/** The record ended without being delivered. */
	ENDED,

	/** The record entered a state with {@code notify: true}. */
	STATE_ENTERED

}
