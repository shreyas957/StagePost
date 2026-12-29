package com.stagepost.engine.move;

/**
 * Why the engine refused a start or an action. The names match the API's error codes.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public enum RefusalReason {

	STALE_VIEW, UNKNOWN_ACTION, ROLE_MISSING, NOT_ALLOWED_HERE, ALREADY_ACTED, INVALID_DATA, CONDITION_FAILED

}
