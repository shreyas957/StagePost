package com.stagepost.engine.definition;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A state in a workflow file. Settings that do not belong to its type are empty, null or false.
 *
 * @param role who can act, or {@link WorkflowDefinition#STARTER}
 * @param notBy people who may not act here: the starter, or anyone who acted in the named state
 * @param notifyTeam the {@code notify} setting: tell the team's system when a record enters this state
 * @param otherwise where a {@code CHOICE} leads when no condition is true; null if the file has none
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record StateDefinition(String name, StateType type, String role, List<String> notBy, List<String> edit,
		boolean notifyTeam, Map<String, ActionDefinition> actions, List<ChoiceBranch> choose, String otherwise,
		boolean deliver, int line) {

	public StateDefinition {
		notBy = List.copyOf(notBy);
		edit = List.copyOf(edit);
		actions = Collections.unmodifiableMap(new LinkedHashMap<>(actions));
		choose = List.copyOf(choose);
	}

	/** The states this one can lead to, as written in the file. */
	public Set<String> targets() {
		Set<String> targets = new LinkedHashSet<>();
		actions.values().forEach(action -> targets.add(action.to()));
		choose.forEach(branch -> targets.add(branch.to()));
		if (otherwise != null) {
			targets.add(otherwise);
		}
		return targets;
	}

}
