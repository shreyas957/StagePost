package com.stagepost.api.instance;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Answer of {@code GET /api/v1/instances/{id}}.
 *
 * <p>Created: 2026-12-29
 *
 * @param instanceId ID of the instance
 * @param workflow name of the workflow
 * @param recordKey what the record is about
 * @param status status of the instance, such as {@code RUNNING}
 * @param state name of the current state
 * @param visit number of the current visit
 * @param revision number of the current version of the data
 * @param starterId ID of the person who started it
 * @param pageUrl link to the team's own page, or null
 * @param errorCode why the last delivery failed, or null
 * @param baseVersion version of the existing record that is being changed, or null
 * @param data the current record
 * @param previousData the record before the change, or null
 * @param availableActions what this caller can do now
 * @param editableFields fields this caller can change now
 * @author Shreyas
 * @since 0.0.1
 */
public record InstanceDetails(UUID instanceId, String workflow, String recordKey, String status, String state,
		int visit, int revision, String starterId, String pageUrl, String errorCode, String baseVersion,
		Map<String, Object> data, Map<String, Object> previousData, List<AvailableAction> availableActions,
		List<String> editableFields) {

	/** Leaves out the data, so that it cannot end up in a log. */
	@Override
	public String toString() {
		return "InstanceDetails[instanceId=" + instanceId + ", status=" + status + ", state=" + state + "]";
	}

}
