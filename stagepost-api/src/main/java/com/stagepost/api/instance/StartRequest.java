package com.stagepost.api.instance;

import java.util.Map;

/**
 * Body of {@code POST /api/v1/instances}. The idempotency key is sent in the header
 * {@value #IDEMPOTENCY_KEY_HEADER}.
 *
 * <p>Created: 2026-12-29
 *
 * @param workflow name of the workflow
 * @param recordKey what the record is about, such as a loan reference
 * @param starterId ID of the person who starts it, as in the login provider ({@code sub})
 * @param pageUrl link to the team's own page for this record, or null
 * @param baseVersion version of the existing record that is being changed, or null
 * @param previousData the existing record, or null
 * @param data the record
 * @author Shreyas
 * @since 0.0.1
 */
public record StartRequest(String workflow, String recordKey, String starterId, String pageUrl, String baseVersion,
		Map<String, Object> previousData, Map<String, Object> data) {

	public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

	/** Leaves out the data, so that it cannot end up in a log. */
	@Override
	public String toString() {
		return "StartRequest[workflow=" + workflow + "]";
	}

}
