package com.stagepost.engine.handler;

import com.stagepost.engine.condition.ConditionEvaluator;
import com.stagepost.engine.condition.ConditionException;
import com.stagepost.engine.definition.ChoiceBranch;
import com.stagepost.engine.definition.StateDefinition;
import com.stagepost.engine.definition.StateType;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.move.ActionRequest;
import com.stagepost.engine.move.InstanceView;
import com.stagepost.engine.move.MoveRefusedException;
import com.stagepost.engine.move.RefusalReason;

/**
 * {@code CHOICE}: moves on at once, to the first branch whose condition is true.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class ChoiceHandler implements StateHandler {

	private final ConditionEvaluator conditions;

	public ChoiceHandler(ConditionEvaluator conditions) {
		this.conditions = conditions;
	}

	@Override
	public StateType type() {
		return StateType.CHOICE;
	}

	@Override
	public MoveResult handle(WorkflowDefinition definition, StateDefinition state, InstanceView instance,
			ActionRequest action) {
		for (ChoiceBranch branch : state.choose()) {
			if (isTrue(branch, state, instance)) {
				return MoveResult.to(branch.to());
			}
		}
		return MoveResult.to(state.otherwise());
	}

	private boolean isTrue(ChoiceBranch branch, StateDefinition state, InstanceView instance) {
		try {
			return conditions.test(branch.when(), instance.data(), instance.previousData(), instance.starter());
		}
		catch (ConditionException ex) {
			throw new MoveRefusedException(RefusalReason.CONDITION_FAILED,
					"A condition in " + state.name() + " could not run: " + ex.getMessage());
		}
	}

}
