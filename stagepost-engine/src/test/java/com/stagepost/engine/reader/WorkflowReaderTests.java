package com.stagepost.engine.reader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;

import com.stagepost.engine.TestFiles;
import com.stagepost.engine.definition.ActionDefinition;
import com.stagepost.engine.definition.ChoiceBranch;
import com.stagepost.engine.definition.FieldDefinition;
import com.stagepost.engine.definition.FieldType;
import com.stagepost.engine.definition.StateDefinition;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.definition.WorkflowProblem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Reading workflow files, and refusing ones that are written wrongly.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class WorkflowReaderTests {

	@Test
	void readsMakerChecker() {
		WorkflowDefinition definition = TestFiles.workflow("beneficiary-change");

		assertEquals("beneficiary-change", definition.workflow());
		assertEquals("beneficiary", definition.recordType());
		assertEquals("check", definition.start());
		assertTrue(definition.oneAtATime());
		assertEquals(List.of("check", "approved", "rejected"), List.copyOf(definition.states().keySet()));
		StateDefinition check = definition.state("check");
		assertEquals("PAYMENTS_CHECKER", check.role());
		assertEquals(List.of("STARTER"), check.notBy());
		assertEquals(new ActionDefinition("reject", "rejected", 1, List.of(), true, 11), check.actions().get("reject"));
		assertTrue(definition.state("approved").deliver());
		assertFalse(definition.state("rejected").deliver());
	}

	@Test
	void readsEverySetting() {
		WorkflowDefinition definition = TestFiles.workflow("purchase-request");

		assertFalse(definition.oneAtATime());
		assertEquals(new FieldDefinition("supplier", FieldType.STRING, true, true, 9), definition.fields().get("supplier"));
		assertEquals(FieldType.DATE, definition.fields().get("neededBy").type());
		assertTrue(definition.state("board").notifyTeam());
		assertEquals(2, definition.state("board").actions().get("approve").people());
		assertEquals(List.of("budget"), definition.state("review").actions().get("forward").requires());
		assertEquals(new ChoiceBranch("record.amount > 1000", "board", 35), definition.state("size-check").choose().get(0));
		assertEquals("manager", definition.state("size-check").otherwise());
	}

	@Test
	void actionNamedNoKeepsItsName() {
		assertTrue(TestFiles.workflow("purchase-request").state("review").actions().containsKey("no"));
	}

	static Stream<TestFiles.Bad> brokenFiles() {
		return TestFiles.bad("broken-files");
	}

	@ParameterizedTest
	@MethodSource("brokenFiles")
	void refusesBrokenFile(TestFiles.Bad file) {
		file.assertOnlyProblem(problems(file.text()));
	}

	@Test
	void refusesTooLargeFile() {
		List<WorkflowProblem> problems = problems(
				"# 63 characters and a line end make 64 bytes in every line here\n".repeat(1025));

		assertEquals(List.of(new WorkflowProblem(1025, "the file is larger than 64 KB")), problems);
	}

	@Test
	void reportsEveryProblem() {
		List<WorkflowProblem> problems = problems("""
				workflow: sample
				colour: red
				start: check
				states:
				  check: { type: END }
				""");

		assertEquals(List.of(1, 2, 5), problems.stream().map(WorkflowProblem::line).toList());
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "# nothing", "text", "[a, b]", "a: 1\n---\nb: 2", "? [a]\n: b", "a: \u0000", "*x" })
	void refusesFilesThatAreNotAWorkflow(String text) {
		assertFalse(problems(text).isEmpty());
	}

	private static List<WorkflowProblem> problems(String text) {
		return assertThrows(InvalidWorkflowException.class, () -> new WorkflowReader().read(text)).problems();
	}

}
