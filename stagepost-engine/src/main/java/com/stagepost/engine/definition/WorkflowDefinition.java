package com.stagepost.engine.definition;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A workflow file after reading. Cannot be changed. States and fields keep the order of the file.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record WorkflowDefinition(String workflow, int workflowLine, String recordType, String start, int startLine,
		boolean oneAtATime, Map<String, FieldDefinition> fields, Map<String, StateDefinition> states) {

	/** In {@code role} and {@code notBy}, the person who started the instance. */
	public static final String STARTER = "STARTER";

	public WorkflowDefinition {
		fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
		states = Collections.unmodifiableMap(new LinkedHashMap<>(states));
	}

	public StateDefinition state(String name) {
		StateDefinition state = states.get(name);
		if (state == null) {
			throw new IllegalStateException("Workflow " + workflow + " has no state " + name);
		}
		return state;
	}

}
