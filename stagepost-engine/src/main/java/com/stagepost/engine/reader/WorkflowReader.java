package com.stagepost.engine.reader;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.stagepost.engine.definition.ActionDefinition;
import com.stagepost.engine.definition.ChoiceBranch;
import com.stagepost.engine.definition.FieldDefinition;
import com.stagepost.engine.definition.FieldType;
import com.stagepost.engine.definition.StateDefinition;
import com.stagepost.engine.definition.StateType;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.definition.WorkflowProblem;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.events.AliasEvent;
import org.yaml.snakeyaml.events.CollectionEndEvent;
import org.yaml.snakeyaml.events.CollectionStartEvent;
import org.yaml.snakeyaml.events.Event;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;
import org.yaml.snakeyaml.nodes.Tag;

/**
 * Reads a workflow file. Finds everything that is wrong with the way it is written; whether the workflow
 * makes sense is the job of {@code WorkflowChecker}.
 *
 * <p>It works on YAML nodes instead of maps, because in a map an action named {@code no} becomes
 * {@code false}, a repeated name silently replaces the first one, and line numbers are lost.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class WorkflowReader {

	static final int MAX_BYTES = 64 * 1024;

	static final int MAX_DEPTH = 10;

	/** @throws InvalidWorkflowException with every problem found */
	public WorkflowDefinition read(String text) {
		refuseTooLarge(text);
		Node root;
		try {
			refuseAliasesAndDepth(text);
			root = new Yaml().compose(new StringReader(text));
		}
		catch (MarkedYAMLException ex) {
			int line = ex.getProblemMark() == null ? 1 : ex.getProblemMark().getLine() + 1;
			throw invalid(line, "not valid YAML: " + ex.getProblem());
		}
		catch (YAMLException ex) {
			throw invalid(1, "not valid YAML");
		}
		if (root == null) {
			throw invalid(1, "the file is empty");
		}
		return new FileReader().read(root);
	}

	private static void refuseTooLarge(String text) {
		byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
		if (bytes.length > MAX_BYTES) {
			int line = 1;
			for (int i = 0; i < MAX_BYTES; i++) {
				if (bytes[i] == '\n') {
					line++;
				}
			}
			throw invalid(line, "the file is larger than 64 KB");
		}
	}

	private static void refuseAliasesAndDepth(String text) {
		int depth = 0;
		for (Event event : new Yaml().parse(new StringReader(text))) {
			int line = event.getStartMark() == null ? 1 : event.getStartMark().getLine() + 1;
			if (event instanceof AliasEvent) {
				throw invalid(line, "YAML aliases are not allowed");
			}
			if (event instanceof CollectionStartEvent && ++depth > MAX_DEPTH) {
				throw invalid(line, "more than " + MAX_DEPTH + " levels");
			}
			if (event instanceof CollectionEndEvent) {
				depth--;
			}
		}
	}

	private static InvalidWorkflowException invalid(int line, String message) {
		return new InvalidWorkflowException(List.of(new WorkflowProblem(line, message)));
	}

	/** Reads one file and collects its problems on the way. */
	private static class FileReader {

		private final List<WorkflowProblem> problems = new ArrayList<>();

		WorkflowDefinition read(Node root) {
			Settings file = settings(root, "the file",
					Set.of("workflow", "recordType", "start", "oneAtATime", "fields", "states"));
			Map<String, FieldDefinition> fields = new LinkedHashMap<>();
			if (file.has("fields")) {
				entries(file.get("fields"), "fields").forEach((name, entry) -> fields.put(name, field(name, entry)));
			}
			Map<String, StateDefinition> states = new LinkedHashMap<>();
			Node statesNode = file.required("states");
			if (statesNode != null) {
				entries(statesNode, "states").forEach((name, entry) -> states.put(name, state(name, entry)));
			}
			WorkflowDefinition definition = new WorkflowDefinition(file.requiredText("workflow"), file.line("workflow"),
					file.requiredText("recordType"), file.requiredText("start"), file.line("start"),
					file.flag("oneAtATime", true), fields, states);
			if (!problems.isEmpty()) {
				problems.sort(Comparator.comparingInt(WorkflowProblem::line));
				throw new InvalidWorkflowException(problems);
			}
			return definition;
		}

		private FieldDefinition field(String name, NodeTuple entry) {
			Settings field = settings(entry, "field " + name, Set.of("type", "required", "masked"));
			FieldType type = field.oneOf("type",
					Map.of("string", FieldType.STRING, "number", FieldType.NUMBER, "boolean", FieldType.BOOLEAN, "date",
							FieldType.DATE));
			return new FieldDefinition(name, type, field.flag("required", false), field.flag("masked", false),
					field.line);
		}

		private StateDefinition state(String name, NodeTuple entry) {
			String where = "state " + name;
			Settings state = settings(entry, where, null);
			StateType type = state.oneOf("type",
					Map.of("TASK", StateType.TASK, "CHOICE", StateType.CHOICE, "END", StateType.END));
			if (type == null) {
				return new StateDefinition(name, null, null, List.of(), List.of(), false, Map.of(), List.of(), null, false,
						state.line);
			}
			state.where = where + " (" + type + ")";
			return switch (type) {
				case TASK -> {
					state.allow(Set.of("type", "role", "notBy", "edit", "notify", "actions"));
					yield new StateDefinition(name, type, state.requiredText("role"), state.names("notBy"),
							state.names("edit"), state.flag("notify", false), actions(where, state), List.of(), null, false,
							state.line);
				}
				case CHOICE -> {
					state.allow(Set.of("type", "choose", "otherwise"));
					yield new StateDefinition(name, type, null, List.of(), List.of(), false, Map.of(),
							branches(where, state), state.has("otherwise") ? state.requiredText("otherwise") : null, false,
							state.line);
				}
				case END -> {
					state.allow(Set.of("type", "deliver"));
					state.required("deliver");
					yield new StateDefinition(name, type, null, List.of(), List.of(), false, Map.of(), List.of(), null,
							state.flag("deliver", false), state.line);
				}
			};
		}

		private Map<String, ActionDefinition> actions(String where, Settings state) {
			Map<String, ActionDefinition> actions = new LinkedHashMap<>();
			Node node = state.required("actions");
			if (node != null) {
				entries(node, where + ", actions").forEach((name, entry) -> {
					Settings action = settings(entry, where + ", action " + name,
							Set.of("to", "people", "requires", "comment"));
					boolean comment = action.has("comment")
							&& action.oneOf("comment", Map.of("required", Boolean.TRUE)) != null;
					actions.put(name, new ActionDefinition(name, action.requiredText("to"), action.number("people", 1),
							action.names("requires"), comment, action.line));
				});
			}
			return actions;
		}

		private List<ChoiceBranch> branches(String where, Settings state) {
			List<ChoiceBranch> branches = new ArrayList<>();
			for (Node node : state.list("choose", true)) {
				Settings branch = settings(node, where + ", choose", Set.of("when", "to"));
				branches.add(new ChoiceBranch(branch.requiredText("when"), branch.requiredText("to"), branch.line));
			}
			return branches;
		}

		/** Names with their values. A name that is repeated or not plain text is a problem. */
		private Map<String, NodeTuple> entries(Node node, String where) {
			Map<String, NodeTuple> entries = new LinkedHashMap<>();
			if (!(node instanceof MappingNode mapping) || mapping.getValue().isEmpty()) {
				problem(node, where + ": must contain names with their settings");
				return entries;
			}
			for (NodeTuple entry : mapping.getValue()) {
				if (!(entry.getKeyNode() instanceof ScalarNode key) || key.getValue().isBlank()) {
					problem(entry.getKeyNode(), where + ": a name must be plain text");
				}
				else if (entries.putIfAbsent(key.getValue(), entry) != null) {
					problem(key, where + ": '" + key.getValue() + "' is there twice");
				}
			}
			return entries;
		}

		private Settings settings(NodeTuple entry, String where, Set<String> allowed) {
			return new Settings(entry.getValueNode(), lineOf(entry.getKeyNode()), where, allowed);
		}

		private Settings settings(Node node, String where, Set<String> allowed) {
			return new Settings(node, lineOf(node), where, allowed);
		}

		private void problem(Node node, String message) {
			problems.add(new WorkflowProblem(lineOf(node), message));
		}

		private static int lineOf(Node node) {
			return node.getStartMark().getLine() + 1;
		}

		/** The settings of one field, state, action or branch. */
		private class Settings {

			private final Map<String, NodeTuple> entries;

			private final int line;

			private String where;

			/** @param allowed the known settings, or null if {@link #allow} is called later */
			Settings(Node node, int line, String where, Set<String> allowed) {
				this.entries = entries(node, where);
				this.line = line;
				this.where = where;
				if (allowed != null) {
					allow(allowed);
				}
			}

			void allow(Set<String> allowed) {
				entries.forEach((name, entry) -> {
					if (!allowed.contains(name)) {
						problem(entry.getKeyNode(), where + ": unknown setting '" + name + "'");
					}
				});
			}

			boolean has(String name) {
				return entries.containsKey(name);
			}

			Node get(String name) {
				return entries.get(name).getValueNode();
			}

			int line(String name) {
				return has(name) ? lineOf(entries.get(name).getKeyNode()) : line;
			}

			Node required(String name) {
				if (has(name)) {
					return get(name);
				}
				// Without any entries the problem is already reported
				if (!entries.isEmpty()) {
					problems.add(new WorkflowProblem(line, where + ": '" + name + "' is missing"));
				}
				return null;
			}

			String requiredText(String name) {
				Node node = required(name);
				return node == null ? null : text(node, name);
			}

			boolean flag(String name, boolean ifMissing) {
				if (!has(name)) {
					return ifMissing;
				}
				Boolean value = oneOf(name, Map.of("true", true, "false", false));
				return value != null && value;
			}

			int number(String name, int ifMissing) {
				if (!has(name)) {
					return ifMissing;
				}
				String text = text(get(name), name);
				try {
					return text == null ? ifMissing : Integer.parseInt(text);
				}
				catch (NumberFormatException ex) {
					problem(get(name), where + ": '" + name + "' must be a whole number");
					return ifMissing;
				}
			}

			<T> T oneOf(String name, Map<String, T> values) {
				String text = requiredText(name);
				if (text != null && !values.containsKey(text)) {
					problem(get(name), where + ": '" + name + "' must be one of " + new TreeSet<>(values.keySet()));
				}
				return text == null ? null : values.get(text);
			}

			List<String> names(String name) {
				List<String> names = new ArrayList<>();
				for (Node node : list(name, false)) {
					String text = text(node, name);
					if (text != null) {
						names.add(text);
					}
				}
				return names;
			}

			List<Node> list(String name, boolean required) {
				Node node = required ? required(name) : has(name) ? get(name) : null;
				if (node == null) {
					return List.of();
				}
				if (node instanceof SequenceNode sequence && !sequence.getValue().isEmpty()) {
					return sequence.getValue();
				}
				problem(node, where + ": '" + name + "' must be a list with at least one entry");
				return List.of();
			}

			private String text(Node node, String name) {
				if (node instanceof ScalarNode scalar && !scalar.getTag().equals(Tag.NULL) && !scalar.getValue().isBlank()) {
					return scalar.getValue();
				}
				problem(node, where + ": '" + name + "' must be text");
				return null;
			}

		}

	}

}
