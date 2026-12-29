package com.stagepost.engine.checker;

import static com.stagepost.engine.definition.WorkflowDefinition.STARTER;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import com.stagepost.core.ActorType;
import com.stagepost.engine.condition.ConditionEvaluator;
import com.stagepost.engine.condition.ConditionException;
import com.stagepost.engine.definition.ActionDefinition;
import com.stagepost.engine.definition.ChoiceBranch;
import com.stagepost.engine.definition.StateDefinition;
import com.stagepost.engine.definition.StateType;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.definition.WorkflowProblem;
import com.stagepost.engine.move.Starter;

/**
 * Checks whether a workflow that was read without problems also makes sense: refusals for drafts that would
 * not work, and warnings for ones that let a record through without a second person.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class WorkflowChecker {

	private static final Starter SAMPLE_STARTER = new Starter("sample", ActorType.PERSON);

	private static final int MAX_NAME = 200;

	private final ConditionEvaluator conditions = new ConditionEvaluator();

	/** @param expectedName the workflow name the draft is uploaded under */
	public CheckResult check(WorkflowDefinition definition, String expectedName) {
		List<WorkflowProblem> refusals = new ArrayList<>();
		if (!definition.workflow().equals(expectedName)) {
			refusals.add(new WorkflowProblem(definition.workflowLine(),
					"the file is for '" + definition.workflow() + "', not for '" + expectedName + "'"));
		}
		checkNames(definition, refusals);
		for (StateDefinition state : definition.states().values()) {
			checkState(definition, state, refusals);
		}
		// With an unknown state, the paths through the workflow say nothing useful
		if (checkTargets(definition, refusals)) {
			checkPaths(definition, refusals);
		}
		refusals.sort(Comparator.comparingInt(WorkflowProblem::line));
		return new CheckResult(refusals, refusals.isEmpty() ? warnings(definition) : List.of());
	}

	/** The workflow's name is part of addresses, and both names are part of a database index. */
	private static void checkNames(WorkflowDefinition definition, List<WorkflowProblem> refusals) {
		String name = definition.workflow();
		if (name.length() > MAX_NAME || !name.equals(name.strip()) || name.equals(".") || name.equals("..")
				|| name.chars().anyMatch(c -> "/\\;%".indexOf(c) >= 0 || Character.isISOControl(c)) || !canBeStored(name)) {
			refusals.add(new WorkflowProblem(definition.workflowLine(), "workflow: the name can have at most " + MAX_NAME
					+ " characters, no spaces around it, and none of / \\ ; %"));
		}
		if (definition.recordType().length() > MAX_NAME || !canBeStored(definition.recordType())) {
			refusals.add(new WorkflowProblem(definition.workflowLine(),
					"recordType: can have at most " + MAX_NAME + " characters, and only ones that can be stored"));
		}
		for (StateDefinition state : definition.states().values()) {
			if (!canBeStored(state.name())) {
				refusals.add(new WorkflowProblem(state.line(), "a state name has a character that cannot be stored"));
			}
			for (ActionDefinition action : state.actions().values()) {
				if (!canBeStored(action.name())) {
					refusals.add(new WorkflowProblem(action.line(), "an action name has a character that cannot be stored"));
				}
			}
		}
	}

	/** PostgreSQL refuses the character 0 and halves of surrogate pairs. */
	private static boolean canBeStored(String text) {
		return text.codePoints().noneMatch(c -> c == 0 || c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE);
	}

	private void checkState(WorkflowDefinition definition, StateDefinition state, List<WorkflowProblem> refusals) {
		String where = "state " + state.name();
		if (state.name().equals(STARTER)) {
			refusals.add(new WorkflowProblem(state.line(), "a state cannot be named STARTER"));
		}
		for (String field : state.edit()) {
			checkField(definition, field, where + ", edit", state.line(), refusals);
		}
		for (String name : state.notBy()) {
			StateDefinition named = definition.states().get(name);
			if (!name.equals(STARTER) && (named == null || named.type() != StateType.TASK)) {
				refusals.add(new WorkflowProblem(state.line(),
						where + ": notBy names '" + name + "', which is not a TASK state or STARTER"));
			}
		}
		if (STARTER.equals(state.role()) && state.notBy().contains(STARTER)) {
			refusals.add(new WorkflowProblem(state.line(), where + ": only the starter can act, and notBy stops the starter"));
		}
		for (ActionDefinition action : state.actions().values()) {
			checkAction(definition, state, action, refusals);
		}
		if (state.type() == StateType.CHOICE && state.otherwise() == null) {
			refusals.add(new WorkflowProblem(state.line(), where + ": 'otherwise' is missing"));
		}
		for (ChoiceBranch branch : state.choose()) {
			checkCondition(definition, where, branch, refusals);
		}
	}

	private static void checkAction(WorkflowDefinition definition, StateDefinition state, ActionDefinition action,
			List<WorkflowProblem> refusals) {
		String where = "state " + state.name() + ", action " + action.name();
		for (String field : action.requires()) {
			checkField(definition, field, where + ", requires", action.line(), refusals);
		}
		if (action.people() < 1) {
			refusals.add(new WorkflowProblem(action.line(), where + ": 'people' must be at least 1"));
		}
		if (action.people() > 1 && STARTER.equals(state.role())) {
			refusals.add(new WorkflowProblem(action.line(), where + ": only the starter can act, so 'people' must be 1"));
		}
		if (action.people() > 1 && !state.edit().isEmpty()) {
			refusals.add(new WorkflowProblem(action.line(),
					where + ": the state has 'edit', so the data could change between the decisions of several people"));
		}
	}

	private static void checkField(WorkflowDefinition definition, String field, String where, int line,
			List<WorkflowProblem> refusals) {
		if (!definition.fields().containsKey(field)) {
			refusals.add(new WorkflowProblem(line, where + ": '" + field + "' is not under 'fields'"));
		}
	}

	private void checkCondition(WorkflowDefinition definition, String where, ChoiceBranch branch,
			List<WorkflowProblem> refusals) {
		try {
			Set<String> unknown = new LinkedHashSet<>(conditions.fields(branch.when()));
			unknown.removeAll(definition.fields().keySet());
			unknown.forEach(field -> checkField(definition, field, where + ", when", branch.line(), refusals));
			if (unknown.isEmpty()) {
				List<Map<String, Object>> records = samples(definition, 0);
				List<Map<String, Object>> previous = samples(definition, 1);
				for (int i = 0; i < records.size(); i++) {
					conditions.test(branch.when(), records.get(i), previous.get(i), SAMPLE_STARTER);
				}
			}
		}
		catch (ConditionException ex) {
			refusals.add(new WorkflowProblem(branch.line(), where + ": " + ex.getMessage()));
		}
	}

	/**
	 * Different values, so that a condition such as {@code a > 0 && b} is tried on both sides. The numbers are
	 * unusual and differ from field to field, so that a correct condition does not divide by zero by accident.
	 *
	 * @param set another number gives other numbers, for the data before the change
	 */
	private static List<Map<String, Object>> samples(WorkflowDefinition definition, int set) {
		List<Map<String, Object>> samples = new ArrayList<>();
		for (boolean flag : List.of(true, false)) {
			for (String number : List.of("7919.37", "-0.0613")) {
				Map<String, Object> sample = new LinkedHashMap<>();
				BigDecimal base = new BigDecimal(number);
				definition.fields().values().forEach(field -> sample.put(field.name(), switch (field.type()) {
					case STRING -> "sample";
					case NUMBER -> base.multiply(new BigDecimal("0.37").multiply(BigDecimal.valueOf(2L * sample.size() + set)).add(BigDecimal.ONE));
					case BOOLEAN -> flag;
					case DATE -> "2026-12-29";
				}));
				samples.add(sample);
			}
		}
		return samples;
	}

	/** Returns whether every state that is named really exists. */
	private static boolean checkTargets(WorkflowDefinition definition, List<WorkflowProblem> refusals) {
		int before = refusals.size();
		Map<String, StateDefinition> states = definition.states();
		if (!states.containsKey(definition.start())) {
			refusals.add(new WorkflowProblem(definition.startLine(), "start: there is no state '" + definition.start() + "'"));
		}
		for (StateDefinition state : states.values()) {
			for (ActionDefinition action : state.actions().values()) {
				checkTarget(states, state, action.to(), action.line(), refusals);
			}
			for (ChoiceBranch branch : state.choose()) {
				checkTarget(states, state, branch.to(), branch.line(), refusals);
			}
			if (state.otherwise() != null) {
				checkTarget(states, state, state.otherwise(), state.line(), refusals);
			}
		}
		return refusals.size() == before;
	}

	private static void checkTarget(Map<String, StateDefinition> states, StateDefinition from, String to, int line,
			List<WorkflowProblem> refusals) {
		if (!states.containsKey(to)) {
			refusals.add(new WorkflowProblem(line, "state " + from.name() + ": there is no state '" + to + "'"));
		}
	}

	private static void checkPaths(WorkflowDefinition definition, List<WorkflowProblem> refusals) {
		Set<String> fromStart = reach(definition, Set.of(definition.start()), StateDefinition::targets);
		Set<String> reportedLoops = new HashSet<>();
		for (StateDefinition state : definition.states().values()) {
			if (!fromStart.contains(state.name())) {
				refusals.add(new WorkflowProblem(state.line(), "state " + state.name() + ": cannot be reached from the start"));
			}
			if (reach(definition, Set.of(state.name()), StateDefinition::targets).stream()
				.noneMatch(name -> definition.state(name).type() == StateType.END)) {
				refusals.add(new WorkflowProblem(state.line(), "state " + state.name() + ": has no way to an END"));
			}
			if (state.type() == StateType.CHOICE && !reportedLoops.contains(state.name())) {
				Set<String> choicesAfter = reach(definition, state.targets(),
						next -> next.type() == StateType.CHOICE ? next.targets() : Set.of());
				if (choicesAfter.contains(state.name())) {
					reportedLoops.addAll(choicesAfter);
					refusals.add(new WorkflowProblem(state.line(),
							"state " + state.name() + ": choices form a loop with no person in it"));
				}
			}
		}
	}

	private static List<WorkflowProblem> warnings(WorkflowDefinition definition) {
		List<WorkflowProblem> warnings = new ArrayList<>();
		if (delivers(definition, Set.of(definition.start()), WorkflowChecker::withoutAnotherPerson)) {
			warnings.add(new WorkflowProblem(definition.startLine(),
					"a record can be delivered without anyone except the starter acting on it"));
		}
		for (StateDefinition editing : definition.states().values()) {
			if (!editing.edit().isEmpty() && delivers(definition, editing.targets(),
					later -> stopsEditor(later, editing) ? Set.of() : later.targets())) {
				warnings.add(new WorkflowProblem(editing.line(), "state " + editing.name()
						+ ": a person can edit the data and no one else acts before it is delivered"));
			}
		}
		return warnings;
	}

	/** Where the starter alone could take the record from here. */
	private static Set<String> withoutAnotherPerson(StateDefinition state) {
		if (state.type() != StateType.TASK) {
			return state.targets();
		}
		Set<String> targets = new HashSet<>();
		if (!state.notBy().contains(STARTER)) {
			state.actions().values().stream().filter(action -> action.people() < 2).forEach(action -> targets.add(action.to()));
		}
		return targets;
	}

	private static boolean stopsEditor(StateDefinition later, StateDefinition editing) {
		return later.notBy().contains(editing.name())
				|| STARTER.equals(editing.role()) && later.notBy().contains(STARTER);
	}

	private static boolean delivers(WorkflowDefinition definition, Set<String> from,
			Function<StateDefinition, Set<String>> next) {
		return reach(definition, from, next).stream().anyMatch(name -> definition.state(name).deliver());
	}

	/** All states on the paths that begin with {@code from}, including those. */
	private static Set<String> reach(WorkflowDefinition definition, Set<String> from,
			Function<StateDefinition, Set<String>> next) {
		Set<String> reached = new HashSet<>();
		Deque<String> open = new ArrayDeque<>(from);
		while (!open.isEmpty()) {
			String name = open.pop();
			if (reached.add(name)) {
				open.addAll(next.apply(definition.state(name)));
			}
		}
		return reached;
	}

}
