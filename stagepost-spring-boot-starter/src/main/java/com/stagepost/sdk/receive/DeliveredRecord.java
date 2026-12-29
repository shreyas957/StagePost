package com.stagepost.sdk.receive;

import java.util.UUID;

/**
 * A finished record.
 *
 * <p>Created: 2026-12-29
 *
 * @param instanceId ID of the instance in StagePost
 * @param workflow name of the workflow
 * @param endState the end state it reached, such as {@code approved}
 * @param recordKey what the record is about, as given at the start
 * @param baseVersion the version given to {@code changing(...)} at the start, or null
 * @param data the record
 * @param <T> the team's class for the record
 * @author Shreyas
 * @since 0.0.1
 */
public record DeliveredRecord<T>(UUID instanceId, String workflow, String endState, String recordKey,
		String baseVersion, T data) {

	/** Leaves out the data, so that it cannot end up in a log. */
	@Override
	public String toString() {
		return "DeliveredRecord[instanceId=" + instanceId + ", endState=" + endState + "]";
	}

}
