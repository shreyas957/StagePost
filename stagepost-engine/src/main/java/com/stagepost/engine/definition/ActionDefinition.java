package com.stagepost.engine.definition;

import java.util.List;

/**
 * An action of a {@code TASK} state.
 *
 * @param people how many different people must choose this action
 * @param requires fields that must have a value before the action is accepted
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record ActionDefinition(String name, String to, int people, List<String> requires, boolean commentRequired,
		int line) {

	public ActionDefinition {
		requires = List.copyOf(requires);
	}

}
