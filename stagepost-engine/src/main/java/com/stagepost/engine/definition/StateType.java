package com.stagepost.engine.definition;

/**
 * The types of state in v1. Each has its own {@code StateHandler}.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public enum StateType {

	/** Waits for a person to choose an action. */
	TASK,

	/** Moves on at once; the first true condition decides where. */
	CHOICE,

	/** The workflow is over. */
	END

}
