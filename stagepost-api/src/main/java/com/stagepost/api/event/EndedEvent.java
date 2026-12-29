package com.stagepost.api.event;

import java.util.UUID;

/**
 * The instance ended and nothing will be delivered.
 *
 * <p>Created: 2026-12-29
 *
 * @param eventId ID of this message
 * @param type always {@code ENDED}
 * @param instanceId ID of the instance
 * @param workflow name of the workflow
 * @param status {@code CLOSED} or {@code CANCELLED}
 * @param endState the end state that was reached, or null after a cancel
 * @param recordKey what the record is about
 * @author Shreyas
 * @since 0.0.1
 */
public record EndedEvent(UUID eventId, EventType type, UUID instanceId, String workflow, String status,
		String endState, String recordKey) implements WorkflowEvent {

	public EndedEvent(UUID eventId, UUID instanceId, String workflow, String status, String endState,
			String recordKey) {
		this(eventId, EventType.ENDED, instanceId, workflow, status, endState, recordKey);
	}

}
