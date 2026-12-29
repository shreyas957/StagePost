package com.stagepost.api.workflow;

/**
 * One problem in an uploaded draft. An {@code INVALID_WORKFLOW} error lists them all under
 * {@code problems}.
 *
 * <p>Created: 2026-12-29
 *
 * @param line line in the file, starting at 1
 * @param message what is wrong
 * @author Shreyas
 * @since 0.0.1
 */
public record WorkflowProblem(int line, String message) {
}
