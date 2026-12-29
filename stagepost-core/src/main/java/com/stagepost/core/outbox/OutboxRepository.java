package com.stagepost.core.outbox;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Stores events until they are sent.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public interface OutboxRepository {

	/** @param deliveryAttempt only for a {@code DELIVER} event, otherwise null */
	void insert(UUID eventId, UUID instanceId, String topic, Integer deliveryAttempt, String payload);

	/** Returns false if another server is sending now. The lock ends with the transaction. */
	boolean tryLock();

	/** The oldest unsent event of each instance, except those for the skipped topics. */
	List<OutboxEvent> findNext(Collection<String> skippedTopics, int limit);

	void markSent(long id, Instant sentAt);

}
