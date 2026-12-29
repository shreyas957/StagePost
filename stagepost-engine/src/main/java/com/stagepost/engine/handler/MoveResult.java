package com.stagepost.engine.handler;

import java.util.Map;

/**
 * What a {@link StateHandler} decided.
 *
 * @param next the state to enter, or null to stay
 * @param newData the whole record if it changed, otherwise null
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record MoveResult(String next, Map<String, Object> newData) {

	public static MoveResult stay() {
		return new MoveResult(null, null);
	}

	public static MoveResult to(String next) {
		return new MoveResult(next, null);
	}

}
