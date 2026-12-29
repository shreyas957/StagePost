package com.stagepost.engine;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.stagepost.engine.condition.ConditionEvaluator;
import com.stagepost.engine.definition.StateDefinition;
import com.stagepost.engine.definition.StateType;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.handler.ChoiceHandler;
import com.stagepost.engine.handler.EndHandler;
import com.stagepost.engine.handler.MoveResult;
import com.stagepost.engine.handler.StateHandler;
import com.stagepost.engine.handler.TaskHandler;
import com.stagepost.engine.move.ActionRequest;
import com.stagepost.engine.move.EnteredVisit;
import com.stagepost.engine.move.Fields;
import com.stagepost.engine.move.InstanceView;
import com.stagepost.engine.move.MoveOutcome;
import com.stagepost.engine.move.MoveRefusedException;
import com.stagepost.engine.move.OfferedAction;
import com.stagepost.engine.move.RefusalReason;
import com.stagepost.engine.move.Starter;

/**
 * Works out what happens when a record starts or a person acts. Saves nothing and knows no workflow by
 * name. Safe to share between threads.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class WorkflowEngine {

	private final Map<StateType, StateHandler> handlers = new EnumMap<>(StateType.class);

	public WorkflowEngine() {
		for (StateHandler handler : List.of(new TaskHandler(), new ChoiceHandler(new ConditionEvaluator()),
				new EndHandler())) {
			handlers.put(handler.type(), handler);
		}
	}

	/**
	 * Puts a new record into the workflow's first state.
	 *
	 * @param previousData the record before the change, or null if there is none
	 * @throws MoveRefusedException if the data does not fit or a condition cannot run
	 */
	public MoveOutcome start(WorkflowDefinition definition, Map<String, Object> data, Map<String, Object> previousData,
			Starter starter) {
		List<String> missing = Fields.withoutValue(Fields.required(definition), data);
		if (!missing.isEmpty()) {
			throw new MoveRefusedException(RefusalReason.INVALID_DATA, "These fields need a value", missing);
		}
		List<String> wrongType = Fields.wrongType(definition, data);
		if (!wrongType.isEmpty()) {
			throw new MoveRefusedException(RefusalReason.INVALID_DATA, "These fields have the wrong type", wrongType);
		}
		InstanceView instance = new InstanceView(data, previousData, starter, definition.start(), 0, List.of());
		return enter(definition, instance, definition.start(), null);
	}

	/**
	 * Takes an action in the current state. The caller has already checked that the instance is running and
	 * that the person may see it.
	 *
	 * @throws MoveRefusedException if the action is not allowed; nothing may be saved then
	 */
	public MoveOutcome act(WorkflowDefinition definition, InstanceView instance, ActionRequest request) {
		StateDefinition state = definition.state(instance.state());
		if (state.type() != StateType.TASK) {
			throw new IllegalStateException("Nobody can act in " + state.name() + ", which is a " + state.type());
		}
		if (request.visit() != instance.visit()) {
			throw new MoveRefusedException(RefusalReason.STALE_VIEW, "The record has moved since the page was opened");
		}
		MoveResult result = handlers.get(state.type()).handle(definition, state, instance, request);
		if (result.next() == null) {
			return new MoveOutcome(result.newData(), List.of(), instance.state(), instance.visit(), false, false);
		}
		return enter(definition, instance, result.next(), result.newData());
	}

	/** The actions this person can take in the current state now; empty if someone else must act. */
	public List<OfferedAction> offer(WorkflowDefinition definition, InstanceView instance, String personId,
			Set<String> roles) {
		StateDefinition state = definition.state(instance.state());
		if (state.type() != StateType.TASK) {
			return List.of();
		}
		try {
			TaskHandler.checkPerson(state, instance, personId, roles);
		}
		catch (MoveRefusedException ex) {
			return List.of();
		}
		return state.actions()
			.values()
			.stream()
			.map(action -> new OfferedAction(action, TaskHandler.peopleSoFar(action, instance)))
			.toList();
	}

	private MoveOutcome enter(WorkflowDefinition definition, InstanceView instance, String first,
			Map<String, Object> newData) {
		Map<String, Object> data = newData == null ? instance.data() : newData;
		List<EnteredVisit> entered = new ArrayList<>();
		String next = first;
		// A second guard. The checker refuses choices that loop, so no state can come twice in one move
		int maxSteps = definition.states().size();
		while (entered.size() < maxSteps) {
			StateDefinition state = definition.state(next);
			int visit = instance.visit() + entered.size() + 1;
			entered.add(new EnteredVisit(visit, state.name()));
			InstanceView here = new InstanceView(data, instance.previousData(), instance.starter(), state.name(), visit,
					instance.actions());
			next = handlers.get(state.type()).handle(definition, state, here, null).next();
			if (next == null) {
				return new MoveOutcome(newData, entered, state.name(), visit, state.type() == StateType.END,
						state.deliver());
			}
		}
		throw new IllegalStateException("Workflow " + definition.workflow() + " did not stop after " + maxSteps + " steps");
	}

}
