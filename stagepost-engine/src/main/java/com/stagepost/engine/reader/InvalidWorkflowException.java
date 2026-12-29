package com.stagepost.engine.reader;

import java.util.List;

import com.stagepost.engine.definition.WorkflowProblem;

/**
 * A workflow file that cannot be read. Holds every problem found.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class InvalidWorkflowException extends RuntimeException {

	private final List<WorkflowProblem> problems;

	public InvalidWorkflowException(List<WorkflowProblem> problems) {
		super("Invalid workflow file: " + problems);
		this.problems = List.copyOf(problems);
	}

	public List<WorkflowProblem> problems() {
		return problems;
	}

}
