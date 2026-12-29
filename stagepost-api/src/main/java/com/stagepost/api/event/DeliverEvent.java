package com.stagepost.api.event;

import java.util.Map;
import java.util.UUID;

/**
 * Hands over a finished record. The only event that carries data, and the only one that is acknowledged.
 *
 * <p>Created: 2026-12-29
 *
 * @param eventId ID of this message; a retry gets a new one
 * @param type always {@code DELIVER}
 * @param instanceId ID of the instance
 * @param attempt 1 for the first delivery, one more after each retry by a person
 * @param workflow name of the workflow
 * @param endState the end state that was reached
 * @param recordKey what the record is about
 * @param baseVersion version of the existing record that is being changed, or null
 * @param data the finished record
 * @author Shreyas
 * @since 0.0.1
 */
public record DeliverEvent(UUID eventId, EventType type, UUID instanceId, int attempt, String workflow,
		String endState, String recordKey, String baseVersion, Map<String, Object> data) implements WorkflowEvent {

	public DeliverEvent(UUID eventId, UUID instanceId, int attempt, String workflow, String endState,
			String recordKey, String baseVersion, Map<String, Object> data) {
		this(eventId, EventType.DELIVER, instanceId, attempt, workflow, endState, recordKey, baseVersion, data);
	}

	/** Leaves out the data, so that it cannot end up in a log. */
	@Override
	public String toString() {
		return "DeliverEvent[instanceId=" + instanceId + ", attempt=" + attempt + "]";
	}

}
