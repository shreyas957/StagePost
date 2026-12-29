package com.stagepost.api.instance;

import java.time.Instant;

/**
 * One action a person took.
 *
 * <p>Created: 2026-12-29
 *
 * @param actorId ID of the person
 * @param action name of the action
 * @param comment the person's reason, or null
 * @param revision version of the data the person agreed to
 * @param actedAt when it happened
 * @author Shreyas
 * @since 0.0.1
 */
public record HistoryAction(String actorId, String action, String comment, int revision, Instant actedAt) {

	/** Leaves out the comment, so that it cannot end up in a log. */
	@Override
	public String toString() {
		return "HistoryAction[action=" + action + ", revision=" + revision + "]";
	}

}
