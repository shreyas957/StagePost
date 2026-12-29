package com.stagepost.server.audit;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds the details of an audit entry, in the order they are written.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public final class AuditDetails {

	private AuditDetails() {
	}

	/** @param namesAndValues name, value, name, value and so on; pairs without a value are left out */
	public static Map<String, Object> of(Object... namesAndValues) {
		Map<String, Object> details = new LinkedHashMap<>();
		for (int i = 0; i < namesAndValues.length; i += 2) {
			if (namesAndValues[i + 1] != null) {
				details.put((String) namesAndValues[i], namesAndValues[i + 1]);
			}
		}
		return details;
	}

}
