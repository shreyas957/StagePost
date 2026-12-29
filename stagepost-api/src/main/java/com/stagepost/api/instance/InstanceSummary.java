package com.stagepost.api.instance;

import java.time.Instant;
import java.util.UUID;

/**
 * One row in a list, such as {@code GET /api/v1/inbox}. Lists never contain record data.
 *
 * <p>Created: 2026-12-29
 *
 * @param instanceId ID of the instance
 * @param workflow name of the workflow
 * @param recordType type of the record, from the workflow file
 * @param recordKey what the record is about
 * @param status status of the instance
 * @param state name of the current state
 * @param visit number of the current visit
 * @param starterId ID of the person who started it
 * @param waitingSince when the record entered the current state
 * @author Shreyas
 * @since 0.0.1
 */
public record InstanceSummary(UUID instanceId, String workflow, String recordType, String recordKey, String status,
		String state, int visit, String starterId, Instant waitingSince) {
}
