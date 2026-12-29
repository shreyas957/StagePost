package com.stagepost.engine.definition;

/**
 * One {@code when} and {@code to} pair of a {@code CHOICE} state.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record ChoiceBranch(String when, String to, int line) {
}
