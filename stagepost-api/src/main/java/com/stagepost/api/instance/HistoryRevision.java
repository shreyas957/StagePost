package com.stagepost.api.instance;

import java.time.Instant;
import java.util.Map;

/**
 * One version of the record's data.
 *
 * <p>Created: 2026-12-29
 *
 * @param revision number of the version
 * @param state state in which it was made
 * @param changedBy ID of the person
 * @param changedAt when it was made
 * @param data the whole record in this version
 * @author Shreyas
 * @since 0.0.1
 */
public record HistoryRevision(int revision, String state, String changedBy, Instant changedAt,
		Map<String, Object> data) {

	/** Leaves out the data, so that it cannot end up in a log. */
	@Override
	public String toString() {
		return "HistoryRevision[revision=" + revision + ", state=" + state + "]";
	}

}
