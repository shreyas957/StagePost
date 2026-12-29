package com.stagepost.engine.move;

/**
 * A state the record entered during a move, with the number of that visit.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record EnteredVisit(int visit, String state) {
}
