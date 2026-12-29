package com.stagepost.core.instance;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * One version of an instance's data.
 *
 * <p>Created: 2026-12-29
 *
 * @param state the state in which it was made
 * @author Shreyas
 * @since 0.0.1
 */
public record InstanceRevision(UUID instanceId, int revision, Map<String, Object> data, String state, String changedBy,
		Instant changedAt) {

	/** Leaves out the record, so that it cannot end up in a log. */
	@Override
	public String toString() {
		return "InstanceRevision[instanceId=" + instanceId + ", revision=" + revision + "]";
	}

}
