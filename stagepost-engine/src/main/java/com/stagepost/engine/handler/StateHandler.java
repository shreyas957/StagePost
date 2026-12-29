package com.stagepost.engine.handler;

import com.stagepost.engine.definition.StateDefinition;
import com.stagepost.engine.definition.StateType;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.move.ActionRequest;
import com.stagepost.engine.move.InstanceView;

/**
 * The behaviour of one type of state. A new type of state is a new handler.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public interface StateHandler {

	StateType type();

	/**
	 * @param action what a person wants to do here, or null if the record has just entered this state
	 */
	MoveResult handle(WorkflowDefinition definition, StateDefinition state, InstanceView instance, ActionRequest action);

}
