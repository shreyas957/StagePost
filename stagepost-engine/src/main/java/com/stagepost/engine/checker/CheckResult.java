package com.stagepost.engine.checker;

import java.util.List;

import com.stagepost.engine.definition.WorkflowProblem;

/**
 * What {@link WorkflowChecker} found. A draft with refusals cannot be saved; one with warnings can be
 * published with a reason.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record CheckResult(List<WorkflowProblem> refusals, List<WorkflowProblem> warnings) {

	public CheckResult {
		refusals = List.copyOf(refusals);
		warnings = List.copyOf(warnings);
	}

}
