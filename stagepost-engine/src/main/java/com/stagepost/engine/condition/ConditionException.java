package com.stagepost.engine.condition;

/**
 * A condition that is not allowed or could not run. The message never shows record data.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class ConditionException extends RuntimeException {

	public ConditionException(String message) {
		super(message);
	}

}
