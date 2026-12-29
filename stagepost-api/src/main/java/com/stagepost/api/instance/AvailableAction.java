package com.stagepost.api.instance;

import java.util.List;

/**
 * An action the caller can take now.
 *
 * <p>Created: 2026-12-29
 *
 * @param name name of the action, from the workflow file
 * @param commentRequired whether a comment must be written
 * @param requires fields that must have a value first
 * @param people how many different people must choose this action
 * @param peopleSoFar how many have chosen it in this visit
 * @author Shreyas
 * @since 0.0.1
 */
public record AvailableAction(String name, boolean commentRequired, List<String> requires, int people,
		int peopleSoFar) {
}
