package com.stagepost.server.instance;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.stagepost.core.client.ClientService;
import com.stagepost.core.instance.StateAction;
import com.stagepost.core.instance.StateVisit;
import com.stagepost.core.instance.WorkflowInstance;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.move.InstanceView;
import com.stagepost.engine.move.PastAction;
import com.stagepost.engine.move.Starter;

/**
 * An instance with everything needed to decide about it.
 *
 * <p>Created: 2026-12-29
 *
 * @param data the current record
 * @param visits oldest first; the last one is the current state
 * @param actions oldest first
 * @author Shreyas
 * @since 0.0.1
 */
public record OpenedInstance(WorkflowInstance instance, ClientService client, WorkflowDefinition definition,
		Map<String, Object> data, List<StateVisit> visits, List<StateAction> actions) {

	public StateVisit current() {
		return visits.getLast();
	}

	/** The instance as the engine sees it. */
	InstanceView view() {
		Map<Integer, String> states = visits.stream().collect(Collectors.toMap(StateVisit::visit, StateVisit::state));
		List<PastAction> past = actions.stream()
			.map(action -> new PastAction(action.visit(), states.get(action.visit()), action.actorId(), action.action()))
			.toList();
		return new InstanceView(data, instance.previousData(), new Starter(instance.starterId(), instance.starterType()),
				current().state(), current().visit(), past);
	}

	/** Leaves out the record, so that it cannot end up in a log. */
	@Override
	public String toString() {
		return "OpenedInstance[" + instance + "]";
	}

}
