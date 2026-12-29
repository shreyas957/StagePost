package com.stagepost.engine.move;

import java.util.List;
import java.util.Map;

/**
 * What the engine may know about a running instance.
 *
 * @param previousData the record before the change, or null if the team sent none
 * @param state the current state
 * @param visit the number of the current visit
 * @param actions all actions so far, also those of earlier visits
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record InstanceView(Map<String, Object> data, Map<String, Object> previousData, Starter starter, String state,
		int visit, List<PastAction> actions) {

	public InstanceView {
		actions = List.copyOf(actions);
	}

}
