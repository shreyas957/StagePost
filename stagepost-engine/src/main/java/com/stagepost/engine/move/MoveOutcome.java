package com.stagepost.engine.move;

import java.util.List;
import java.util.Map;

/**
 * What the server must save after a start or an action.
 *
 * @param newData the whole record if the action changed it, otherwise null
 * @param entered the visits entered, in order; empty if more people are still needed
 * @param state the state the record is in now
 * @param visit the visit the record is in now
 * @param ended true if {@code state} is an {@code END}
 * @param deliver true if the finished record goes to the team
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record MoveOutcome(Map<String, Object> newData, List<EnteredVisit> entered, String state, int visit,
		boolean ended, boolean deliver) {

	public MoveOutcome {
		entered = List.copyOf(entered);
	}

}
