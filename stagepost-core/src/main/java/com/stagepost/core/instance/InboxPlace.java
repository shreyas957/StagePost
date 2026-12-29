package com.stagepost.core.instance;

import java.util.List;

/**
 * A state in which one person may act, and which records there are not for that person.
 *
 * <p>Created: 2026-12-29
 *
 * @param starterOnly only records this person started
 * @param notStarter only records this person did not start
 * @param notStates only records on which this person did not act in any of these states
 * @author Shreyas
 * @since 0.0.1
 */
public record InboxPlace(long versionId, String state, boolean starterOnly, boolean notStarter,
		List<String> notStates) {

	public InboxPlace {
		notStates = List.copyOf(notStates);
	}

}
