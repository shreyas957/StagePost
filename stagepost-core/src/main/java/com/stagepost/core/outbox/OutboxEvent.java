package com.stagepost.core.outbox;

import java.time.Instant;
import java.util.UUID;

/**
 * An event for a team's application, saved together with the change that caused it.
 *
 * <p>Created: 2026-12-29
 *
 * @param id null until it is saved
 * @param deliveryAttempt only for a {@code DELIVER} event, otherwise null
 * @param payload the message as JSON
 * @param sentAt null until Kafka has it
 * @author Shreyas
 * @since 0.0.1
 */
public record OutboxEvent(Long id, UUID eventId, UUID instanceId, String topic, Integer deliveryAttempt, String payload,
		Instant createdAt, Instant sentAt) {

	/** Leaves out the payload, so that record data cannot end up in a log. */
	@Override
	public String toString() {
		return "OutboxEvent[id=" + id + ", instanceId=" + instanceId + ", topic=" + topic + "]";
	}

}
