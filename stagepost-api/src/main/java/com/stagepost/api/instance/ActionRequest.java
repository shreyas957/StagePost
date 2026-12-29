package com.stagepost.api.instance;

import java.util.Map;

/**
 * Body of {@code POST /api/v1/instances/{id}/actions}.
 *
 * <p>Created: 2026-12-29
 *
 * @param visit the visit the person was looking at
 * @param action name of the action, from the workflow file
 * @param comment the person's reason, or null
 * @param changes new values for fields the state allows to edit, or null
 * @author Shreyas
 * @since 0.0.1
 */
public record ActionRequest(Integer visit, String action, String comment, Map<String, Object> changes) {

	/** Without the comment and the changes, because this may be logged. */
	@Override
	public String toString() {
		return "ActionRequest[visit=" + visit + ", action=" + action + "]";
	}

}
