package com.stagepost.engine.handler;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.stagepost.engine.definition.ActionDefinition;
import com.stagepost.engine.definition.StateDefinition;
import com.stagepost.engine.definition.StateType;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.move.ActionRequest;
import com.stagepost.engine.move.Fields;
import com.stagepost.engine.move.InstanceView;
import com.stagepost.engine.move.MoveRefusedException;
import com.stagepost.engine.move.PastAction;
import com.stagepost.engine.move.RefusalReason;

/**
 * {@code TASK}: waits for a person, and decides whether that person may take the action.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class TaskHandler implements StateHandler {

	@Override
	public StateType type() {
		return StateType.TASK;
	}

	/** The order of these checks is part of the API; see "The order of the checks" in docs/workflows/who-may-act.md. */
	@Override
	public MoveResult handle(WorkflowDefinition definition, StateDefinition state, InstanceView instance,
			ActionRequest request) {
		if (request == null) {
			return MoveResult.stay();
		}
		ActionDefinition action = state.actions().get(request.action());
		if (action == null) {
			throw new MoveRefusedException(RefusalReason.UNKNOWN_ACTION, "This state has no such action");
		}
		checkPerson(state, instance, request.actorId(), request.roles());
		Map<String, Object> newData = change(definition, state, instance, request);
		checkRequired(action, newData == null ? instance.data() : newData, request);
		return new MoveResult(enoughPeople(action, instance) ? action.to() : null, newData);
	}

	/** @throws MoveRefusedException if this person can take no action at all here */
	public static void checkPerson(StateDefinition state, InstanceView instance, String person, Set<String> roles) {
		boolean isStarter = person.equals(instance.starter().id());
		if (state.role().equals(WorkflowDefinition.STARTER) ? !isStarter : !roles.contains(state.role())) {
			throw new MoveRefusedException(RefusalReason.ROLE_MISSING, "This state needs the role " + state.role());
		}
		boolean actedInNamedState = instance.actions()
			.stream()
			.anyMatch(past -> past.actorId().equals(person) && state.notBy().contains(past.state()));
		if (actedInNamedState || isStarter && state.notBy().contains(WorkflowDefinition.STARTER)) {
			throw new MoveRefusedException(RefusalReason.NOT_ALLOWED_HERE, "Someone else must act in this state");
		}
		if (inThisVisit(instance).anyMatch(past -> past.actorId().equals(person))) {
			throw new MoveRefusedException(RefusalReason.ALREADY_ACTED, "You have already acted in this visit");
		}
	}

	/** Returns the changed record, or null if nothing is different. */
	private static Map<String, Object> change(WorkflowDefinition definition, StateDefinition state,
			InstanceView instance, ActionRequest request) {
		Map<String, Object> changes = request.changes();
		refuseIfAny("These fields cannot be edited here",
				changes.keySet().stream().filter(name -> !state.edit().contains(name)).sorted().toList());
		refuseIfAny("These fields have the wrong type", Fields.wrongType(definition, changes));
		refuseIfAny("These fields must keep a value",
				Fields.required(definition)
					.stream()
					.filter(name -> changes.containsKey(name) && !Fields.hasValue(changes.get(name)))
					.toList());
		if (changes.entrySet().stream().allMatch(e -> Fields.same(e.getValue(), instance.data().get(e.getKey())))) {
			return null;
		}
		Map<String, Object> newData = new LinkedHashMap<>(instance.data());
		newData.putAll(changes);
		return newData;
	}

	private static void checkRequired(ActionDefinition action, Map<String, Object> data, ActionRequest request) {
		refuseIfAny("These fields need a value first", Fields.withoutValue(action.requires(), data));
		if (action.commentRequired() && !Fields.hasValue(request.comment())) {
			throw new MoveRefusedException(RefusalReason.INVALID_DATA, "This action needs a comment");
		}
	}

	private static boolean enoughPeople(ActionDefinition action, InstanceView instance) {
		return peopleSoFar(action, instance) + 1 >= action.people();
	}

	/** Nobody acts twice in a visit, so earlier actions are always from different people. */
	public static int peopleSoFar(ActionDefinition action, InstanceView instance) {
		return (int) inThisVisit(instance).filter(past -> past.action().equals(action.name())).count();
	}

	private static Stream<PastAction> inThisVisit(InstanceView instance) {
		return instance.actions().stream().filter(past -> past.visit() == instance.visit());
	}

	private static void refuseIfAny(String message, List<String> fields) {
		if (!fields.isEmpty()) {
			throw new MoveRefusedException(RefusalReason.INVALID_DATA, message, fields);
		}
	}

}
