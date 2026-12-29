package com.stagepost.engine.checker;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Stream;

import com.stagepost.engine.TestFiles;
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

}
