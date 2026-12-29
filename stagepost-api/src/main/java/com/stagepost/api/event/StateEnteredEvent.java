package com.stagepost.api.event;

import java.util.UUID;

/**
 * The record entered a state with {@code notify: true}.
 *
 * <p>Created: 2026-12-29
 *
 * @param eventId ID of this message
 * @param type always {@code STATE_ENTERED}
 * @param instanceId ID of the instance
 * @param workflow name of the workflow
 * @param state name of the state
 * @param visit number of the visit
 * @param recordKey what the record is about
 * @author Shreyas
 * @since 0.0.1
 */
public record StateEnteredEvent(UUID eventId, EventType type, UUID instanceId, String workflow, String state,
		int visit, String recordKey) implements WorkflowEvent {

	public StateEnteredEvent(UUID eventId, UUID instanceId, String workflow, String state, int visit,
			String recordKey) {
		this(eventId, EventType.STATE_ENTERED, instanceId, workflow, state, visit, recordKey);
	}

}
