package com.stagepost.engine.handler;

import com.stagepost.engine.definition.StateDefinition;
import com.stagepost.engine.definition.StateType;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.move.ActionRequest;
import com.stagepost.engine.move.InstanceView;

/**
 * {@code END}: the record stays here.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class EndHandler implements StateHandler {

	@Override
	public StateType type() {
		return StateType.END;
	}

	@Override
	public MoveResult handle(WorkflowDefinition definition, StateDefinition state, InstanceView instance,
			ActionRequest action) {
		return MoveResult.stay();
	}

}
