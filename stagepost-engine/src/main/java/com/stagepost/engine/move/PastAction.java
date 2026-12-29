package com.stagepost.engine.move;

/**
 * An action someone took earlier, in any visit.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record PastAction(int visit, String state, String actorId, String action) {
}
