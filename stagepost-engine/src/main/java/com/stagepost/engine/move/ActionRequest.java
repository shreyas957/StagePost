package com.stagepost.engine.move;

import java.util.Map;
import java.util.Set;

/**
 * The action a person wants to take.
 *
 * @param visit the visit the person was looking at
 * @param changes new values by field name, empty if there are none; null clears a field
 * @param comment the reason, or null
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record ActionRequest(String actorId, Set<String> roles, int visit, String action, Map<String, Object> changes,
		String comment) {

	public ActionRequest {
		roles = Set.copyOf(roles);
	}

}
