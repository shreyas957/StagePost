package com.stagepost.core.instance;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.stagepost.core.ActorType;

/**
 * One record moving through one workflow. Every change locks this row first.
 *
 * <p>Created: 2026-12-29
 *
 * @param oneAtATime whether the workflow allows only one open instance per record
 * @param revision number of the current data in {@link InstanceRevision}
 * @param attempt 0 until the first delivery
 * @param onBehalfOf for v2; always null
 * @param baseVersion version of the existing record that is being changed, or null
 * @param previousData the existing record, or null
 * @param requestHash SHA-256 of the start request, to recognise a key that is used for something else
 * @param deliverySentAt when Kafka took the current delivery, or null
 * @param errorCode why the last delivery failed, or null
 * @author Shreyas
 * @since 0.0.1
 */
public record WorkflowInstance(UUID id, long clientServiceId, long workflowVersionId, String recordType,
		String recordKey, boolean oneAtATime, InstanceStatus status, int revision, int attempt, String starterId,
		ActorType starterType, String onBehalfOf, String baseVersion, Map<String, Object> previousData,
		String idempotencyKey, byte[] requestHash, String pageUrl, Instant deliverySentAt, String errorCode,
		Instant createdAt, Instant updatedAt) {

	/** Leaves out the record, so that it cannot end up in a log. */
	@Override
	public String toString() {
		return "WorkflowInstance[id=" + id + ", status=" + status + "]";
	}

}
