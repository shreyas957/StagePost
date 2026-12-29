package com.stagepost.engine.checker;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Stream;

import com.stagepost.engine.TestFiles;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.definition.WorkflowProblem;
import com.stagepost.engine.reader.WorkflowReader;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * One draft per refusal and per warning, each written to have only that problem.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class WorkflowCheckerTests {

	private final WorkflowChecker checker = new WorkflowChecker();

	@ParameterizedTest
	@ValueSource(strings = { "beneficiary-change", "purchase-request", "loan-application" })
	void acceptsWithoutWarnings(String name) {
		assertEquals(new CheckResult(List.of(), List.of()), checker.check(TestFiles.workflow(name), name));
	}

	static Stream<TestFiles.Bad> refusedDrafts() {
		return TestFiles.bad("refused-drafts");
	}

	@ParameterizedTest
	@MethodSource("refusedDrafts")
	void refusesDraft(TestFiles.Bad file) {
		CheckResult result = checker.check(new WorkflowReader().read(file.text()), "sample");

		file.assertOnlyProblem(result.refusals());
		assertEquals(List.of(), result.warnings());
	}

	static Stream<TestFiles.Bad> warnedDrafts() {
		return TestFiles.bad("warned-drafts");
	}

	@ParameterizedTest
	@MethodSource("warnedDrafts")
	void warnsAboutDraft(TestFiles.Bad file) {
		CheckResult result = checker.check(new WorkflowReader().read(file.text()), "sample");

		assertEquals(List.of(), result.refusals());
		file.assertOnlyProblem(result.warnings());
	}

	/** With the same sample number for both, this would divide by zero. */
	@Test
	void acceptsDividingByADifference() {
		List<WorkflowProblem> refusals = refusals("""
				workflow: sample
				recordType: thing
				start: size
				fields:
				  loan: { type: number }
				  value: { type: number }
				  debt: { type: number }
				states:
				  size:
				    type: CHOICE
				    choose:
				      - { when: "record.loan / (record.value - record.debt) > 0.8", to: check }
				    otherwise: check
				  check:
				    type: TASK
				    role: CHECKER
				    notBy: [STARTER]
				    actions:
				      approve: { to: done }
				  done: { type: END, deliver: true }
				""");

		assertEquals(List.of(), refusals);
	}

	@Test
	void acceptsDividingByTheDifferenceToThePreviousValue() {
		assertEquals(List.of(), refusals("""
				workflow: sample
				recordType: thing
				start: size
				fields: { limit: { type: number } }
				states:
				  size:
				    type: CHOICE
				    choose:
				      - { when: "record.limit / (record.limit - previous.limit) > 2", to: done }
				    otherwise: done
				  done: { type: END, deliver: false }
				"""));
	}

	/** They would fail in the database, or could never be opened under their address. */
	@ParameterizedTest
	@ValueSource(strings = { "workflow: \"a\\0b\"", "recordType: \"a\\0b\"", "recordType: \"a\\ud800b\"", "workflow: a/b",
			"workflow: a;b", "workflow: 'a%b'", "workflow: 'a\\b'", "workflow: ..", "workflow: ' a'", "workflow: LONG",
			"recordType: LONG", "to: \"b\\0\"", "go: \"b\\0\"" })
	void refusesNamesThatCannotBeUsed(String setting) {
		String value = setting.substring(setting.indexOf(':') + 2).replace("LONG", "x".repeat(201));
		String file = """
				workflow: %s
				recordType: %s
				start: check
				states:
				  check:
				    type: TASK
				    role: CHECKER
				    notBy: [STARTER]
				    actions:
				      %s: { to: %s }
				  %4$s: { type: END, deliver: true }
				""".formatted(setting.startsWith("workflow") ? value : "sample",
				setting.startsWith("recordType") ? value : "thing", setting.startsWith("go") ? value : "go",
				setting.startsWith("to") ? value : "done");
		WorkflowDefinition definition = new WorkflowReader().read(file);

		assertEquals(1, checker.check(definition, definition.workflow()).refusals().size());
	}

	private List<WorkflowProblem> refusals(String file) {
		return checker.check(new WorkflowReader().read(file), "sample").refusals();
	}

}
