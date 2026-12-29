package com.stagepost.core.instance;

import java.time.Instant;
import java.util.UUID;

/**
 * An instance in a list, with its current state. Never holds record data.
 *
 * <p>Created: 2026-12-29
 *
 * @param enteredAt when it entered the current state
 * @author Shreyas
 * @since 0.0.1
 */
public record InstanceRow(UUID id, long clientServiceId, long workflowVersionId, String recordType, String recordKey,
		InstanceStatus status, String errorCode, String starterId, String state, int visit, Instant enteredAt) {
}
