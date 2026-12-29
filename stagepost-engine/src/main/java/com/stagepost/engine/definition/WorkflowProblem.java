package com.stagepost.engine.definition;

/**
 * Something wrong in a workflow file, or a warning about it.
 *
 * @param line line in the file, starting at 1
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record WorkflowProblem(int line, String message) {
}
