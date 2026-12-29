package com.stagepost.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.stagepost.core.ActorType;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.move.ActionRequest;
import com.stagepost.engine.move.EnteredVisit;
import com.stagepost.engine.move.InstanceView;
import com.stagepost.engine.move.MoveOutcome;
import com.stagepost.engine.move.MoveRefusedException;
import com.stagepost.engine.move.PastAction;
import com.stagepost.engine.move.RefusalReason;
import com.stagepost.engine.move.Starter;
import com.stagepost.engine.reader.WorkflowReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Moves records through whole workflows in memory, and tries everything a task must refuse.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class WorkflowEngineTests {

	private static final Map<String, Object> LARGE = Map.of("amount", 5000, "supplier", "ACME", "note", List.of("kept"));

	private static final Map<String, Object> SMALL = Map.of("amount", 1000, "supplier", "ACME");

	private static final Map<String, Object> BUDGET = Map.of("budget", "B-1");

	// Maker-checker

	@Test
	void checkerApproves() {
		Running record = start("beneficiary-change", Map.of("iban", "DE00"));
		assertEquals("check", record.state);
		assertEquals(1, record.visit);

		MoveOutcome outcome = record.act("checker:PAYMENTS_CHECKER", "approve");

		assertEquals(new MoveOutcome(null, List.of(new EnteredVisit(2, "approved")), "approved", 2, true, true), outcome);
		assertEquals(Map.of("iban", "DE00"), record.data);
	}

	@Test
	void checkerRejectsWithAReason() {
		Running record = start("beneficiary-change", Map.of());
		record.refused(RefusalReason.INVALID_DATA, "checker:PAYMENTS_CHECKER", "reject");
		record.refused(RefusalReason.INVALID_DATA, "checker:PAYMENTS_CHECKER", "reject", Map.of(), "  ");

		MoveOutcome outcome = record.act("checker:PAYMENTS_CHECKER", "reject", Map.of(), "Wrong name");

		assertTrue(outcome.ended());
		assertFalse(outcome.deliver());
	}

	@Test
	void makerCannotCheck() {
		start("beneficiary-change", Map.of()).refused(RefusalReason.NOT_ALLOWED_HERE, "starter:PAYMENTS_CHECKER", "approve");
	}

	// Start

	@Test
	void startNeedsRequiredFields() {
		Map<String, Object> data = new HashMap<>();
		data.put("amount", null);
		data.put("supplier", " ");

		MoveRefusedException refusal = assertThrows(MoveRefusedException.class, () -> start("purchase-request", data));

		assertEquals(RefusalReason.INVALID_DATA, refusal.reason());
		assertEquals(List.of("amount", "supplier"), refusal.fields());
	}

	@ParameterizedTest
	@CsvSource({ "budget, 5", "urgent, yes", "neededBy, 2026-02-30", "neededBy, 29.12.2026", "neededBy, +12026-01-01" })
	void startRefusesWrongTypeWithoutShowingTheValue(String field, String text) {
		Map<String, Object> data = new HashMap<>(SMALL);
		data.put(field, field.equals("budget") ? Integer.valueOf(text) : text);

		MoveRefusedException refusal = assertThrows(MoveRefusedException.class, () -> start("purchase-request", data));

		assertEquals(List.of(field), refusal.fields());
		assertFalse(refusal.getMessage().contains(text));
	}

	@Test
	void startCanBeginWithAChoiceThatReadsPreviousData() {
		WorkflowDefinition definition = new WorkflowReader().read("""
				workflow: sample
				recordType: thing
				start: changed
				fields: { amount: { type: number } }
				states:
				  changed:
				    type: CHOICE
				    choose: [ { when: "record.amount != previous.amount", to: check } ]
				    otherwise: done
				  check: { type: TASK, role: CHECKER, actions: { approve: { to: done } } }
				  done: { type: END, deliver: false }
				""");
		WorkflowEngine engine = new WorkflowEngine();
		Starter starter = new Starter("starter", ActorType.PERSON);

		assertEquals("check", engine.start(definition, Map.of("amount", 5), Map.of("amount", 4), starter).state());
		assertEquals(new MoveOutcome(null, List.of(new EnteredVisit(1, "changed"), new EnteredVisit(2, "done")), "done", 2,
				true, false), engine.start(definition, Map.of("amount", 5), Map.of("amount", 5.0), starter));
		assertEquals(RefusalReason.CONDITION_FAILED, assertThrows(MoveRefusedException.class,
				() -> engine.start(definition, Map.of("amount", 5), null, starter)).reason());
	}

	// Choices, loops and several people

	@Test
	void choiceDecidesByAmount() {
		Running small = start("purchase-request", SMALL);
		small.act("rita:REVIEWER", "forward", BUDGET, null);
		assertEquals("manager", small.state);

		Running large = start("purchase-request", LARGE);
		MoveOutcome outcome = large.act("rita:REVIEWER", "forward", BUDGET, null);
		assertEquals(List.of(new EnteredVisit(2, "size-check"), new EnteredVisit(3, "board")), outcome.entered());
	}

	@Test
	void askResubmitAndTwoApprovals() {
		Running record = start("purchase-request", SMALL);
		record.act("rita:REVIEWER", "ask", Map.of(), "Is the amount right?");
		assertEquals("correct", record.state);
		record.act("starter:", "resubmit", Map.of("amount", 5000), null);
		assertEquals("review", record.state);
		record.act("rita:REVIEWER", "forward", BUDGET, null);
		assertEquals("board", record.state);

		MoveOutcome first = record.act("bea:BOARD", "approve");
		assertEquals(new MoveOutcome(null, List.of(), "board", 5, false, false), first);
		MoveOutcome second = record.act("bob:BOARD", "approve");

		assertTrue(second.deliver());
		assertEquals("ordered", record.state);
		assertEquals(Map.of("amount", 5000, "supplier", "ACME", "budget", "B-1"), record.data);
	}

	@Test
	void oneDeclineEndsIt() {
		Running record = atBoard();
		record.act("bea:BOARD", "approve");

		MoveOutcome outcome = record.act("bob:BOARD", "decline", Map.of(), "Too expensive");

		assertTrue(outcome.ended());
		assertFalse(outcome.deliver());
	}

	@Test
	void differentActionsAreCountedSeparately() {
		Running record = atBoard();
		record.act("bea:BOARD", "approve");
		record.act("bob:BOARD", "back");
		assertEquals("board", record.state);
		record.act("ben:BOARD", "back");
		assertEquals("review", record.state);
	}

	@Test
	void loopBackNeedsFreshApprovals() {
		Running record = atBoard();
		record.act("bea:BOARD", "approve");
		record.act("bob:BOARD", "back");
		record.act("ben:BOARD", "back");
		record.act("rita:REVIEWER", "forward");
		assertEquals("board", record.state);

		record.act("bob:BOARD", "approve");
		assertEquals("board", record.state);
		record.act("bea:BOARD", "approve");
		assertEquals("ordered", record.state);
	}

	@Test
	void notByLooksAtEveryVisit() {
		Running record = start("purchase-request", SMALL);
		record.act("rita:REVIEWER", "forward", BUDGET, null);
		record.act("mia:MANAGER", "back");
		record.act("rob:REVIEWER", "forward");

		record.refused(RefusalReason.NOT_ALLOWED_HERE, "rita:MANAGER", "approve");
		record.refused(RefusalReason.NOT_ALLOWED_HERE, "rob:MANAGER", "approve");
		record.act("mia:MANAGER", "approve");
		assertEquals("ordered", record.state);
	}

	// The loan example

	@Test
	void loanGoesThroughAskAndResubmitToTheCommittee() {
		Running loan = start("loan-application", Map.of("amount", 400000, "country", "SG", "product", "HOME"));
		loan.act("ben:LOAN_OFFICER", "ask", Map.of(), "Is the amount right?");
		assertEquals("customer-reply", loan.state);
		loan.act("starter:LOAN_OFFICER", "resubmit", Map.of("amount", 620000), null);
		assertEquals("document-check", loan.state);
		loan.act("ben:LOAN_OFFICER", "accept");
		MoveOutcome review = loan.act("cleo:CREDIT_ANALYST", "done", Map.of("riskScore", 42), null);
		assertEquals(List.of(new EnteredVisit(5, "size-check"), new EnteredVisit(6, "committee")), review.entered());

		loan.refused(RefusalReason.NOT_ALLOWED_HERE, "cleo:LOAN_COMMITTEE", "approve");
		loan.act("dana:LOAN_COMMITTEE", "approve");
		assertEquals("committee", loan.state);
		assertTrue(loan.act("eli:LOAN_COMMITTEE", "approve").deliver());
		assertEquals("approved", loan.state);
		assertEquals(Map.of("amount", 620000, "country", "SG", "product", "HOME", "riskScore", 42), loan.data);
	}

	@ParameterizedTest
	@CsvSource({ "500000, 70, manager-approval", "500001, 1, committee", "1000, 71, committee" })
	void loanSizeAndRiskDecideWhoApproves(int amount, int riskScore, String state) {
		Running loan = start("loan-application", Map.of("amount", amount, "country", "SG"));
		loan.act("ben:LOAN_OFFICER", "accept");
		loan.act("cleo:CREDIT_ANALYST", "done", Map.of("riskScore", riskScore), null);
		assertEquals(state, loan.state);
	}

	// What a person is offered

	@Test
	void offersActionsOnlyToPeopleWhoMayAct() {
		Running record = atBoard();
		record.act("bea:BOARD", "approve");

		assertEquals(List.of("approve 1/2", "back 0/2", "decline 0/1"), record.offered("bob:BOARD").stream().sorted().toList());
		assertEquals(List.of(), record.offered("bea:BOARD"));
		assertEquals(List.of(), record.offered("bob:MANAGER"));
		record.act("bob:BOARD", "approve");
		assertEquals(List.of(), record.offered("ben:BOARD"));
	}

	// Refusals of a task

	@Test
	void refusesOldVisitBeforeUnknownAction() {
		Running record = start("purchase-request", SMALL);
		record.act("rita:REVIEWER", "ask", Map.of(), "Why?");
		record.seenVisit = 1;

		record.refused(RefusalReason.STALE_VIEW, "rita:REVIEWER", "ask");
	}

	@Test
	void refusesUnknownActionBeforeRole() {
		start("purchase-request", SMALL).refused(RefusalReason.UNKNOWN_ACTION, "someone:", "approve");
	}

	@Test
	void refusesWithoutTheRole() {
		Running record = start("purchase-request", SMALL);
		record.refused(RefusalReason.ROLE_MISSING, "starter:reviewer", "forward");
		record.act("rita:REVIEWER", "ask", Map.of(), "Why?");

		record.refused(RefusalReason.ROLE_MISSING, "rita:STARTER", "resubmit");
	}

	@Test
	void refusesSecondActionInOneVisit() {
		Running record = atBoard();
		record.act("bea:BOARD", "approve");

		record.refused(RefusalReason.ALREADY_ACTED, "bea:BOARD", "decline");
	}

	@Test
	void refusesPersonBeforeData() {
		start("purchase-request", SMALL).refused(RefusalReason.NOT_ALLOWED_HERE, "starter:REVIEWER", "forward",
				Map.of("amount", 1), null);
	}

	@Test
	void refusesFieldThatCannotBeEdited() {
		Running record = start("purchase-request", SMALL);

		MoveRefusedException refusal = record.refused(RefusalReason.INVALID_DATA, "rita:REVIEWER", "forward",
				Map.of("budget", "B-1", "amount", 1, "extra", 2), null);

		assertEquals(List.of("amount", "extra"), refusal.fields());
	}

	@Test
	void refusesChangeOfWrongType() {
		start("purchase-request", SMALL).refused(RefusalReason.INVALID_DATA, "rita:REVIEWER", "forward",
				Map.of("budget", 5), null);
	}

	@Test
	void refusesMissingRequires() {
		Running record = start("purchase-request", SMALL);

		record.refused(RefusalReason.INVALID_DATA, "rita:REVIEWER", "forward");
		record.refused(RefusalReason.INVALID_DATA, "rita:REVIEWER", "forward", Map.of("budget", " "), null);
	}

	@Test
	void clearsAnOptionalFieldButNeverARequiredOne() {
		Map<String, Object> data = new HashMap<>(SMALL);
		data.put("neededBy", "2026-12-31");
		Running record = start("purchase-request", data);
		Map<String, Object> clear = new HashMap<>();
		clear.put("neededBy", null);
		record.act("rita:REVIEWER", "ask", clear, "When?");
		assertNull(record.data.get("neededBy"));

		clear.clear();
		clear.put("amount", null);
		record.refused(RefusalReason.INVALID_DATA, "starter:", "resubmit", clear, null);
		record.refused(RefusalReason.INVALID_DATA, "starter:", "resubmit", Map.of("supplier", ""), null);
	}

	@Test
	void sameValueIsNotAChange() {
		Running record = start("purchase-request", SMALL);
		record.act("rita:REVIEWER", "ask", Map.of(), "Sure?");

		assertNull(record.act("starter:", "resubmit", Map.of("amount", 1000.0), null).newData());
	}

	private static Running atBoard() {
		Running record = start("purchase-request", LARGE);
		record.act("rita:REVIEWER", "forward", BUDGET, null);
		assertEquals("board", record.state);
		return record;
	}

	private static Running start(String workflow, Map<String, Object> data) {
		return new Running(TestFiles.workflow(workflow), data);
	}

	/** Remembers what the server will save. People are written as "id:ROLE". */
	private static class Running {

		private final WorkflowEngine engine = new WorkflowEngine();

		private final Starter starter = new Starter("starter", ActorType.PERSON);

		private final WorkflowDefinition definition;

		private final List<PastAction> actions = new ArrayList<>();

		private Map<String, Object> data;

		private String state;

		private int visit;

		/** The visit people have on their page. */
		private int seenVisit;

		Running(WorkflowDefinition definition, Map<String, Object> data) {
			this.definition = definition;
			this.data = data;
			save(engine.start(definition, data, null, starter));
		}

		MoveOutcome act(String person, String action) {
			return act(person, action, Map.of(), null);
		}

		MoveOutcome act(String person, String action, Map<String, Object> changes, String comment) {
			String[] parts = person.split(":", 2);
			MoveOutcome outcome = engine.act(definition, view(),
					new ActionRequest(parts[0], Set.of(parts[1]), seenVisit, action, changes, comment));
			actions.add(new PastAction(visit, state, parts[0], action));
			save(outcome);
			return outcome;
		}

		MoveRefusedException refused(RefusalReason reason, String person, String action) {
			return refused(reason, person, action, Map.of(), null);
		}

		MoveRefusedException refused(RefusalReason reason, String person, String action, Map<String, Object> changes,
				String comment) {
			MoveRefusedException refusal = assertThrows(MoveRefusedException.class,
					() -> act(person, action, changes, comment));
			assertEquals(reason, refusal.reason());
			return refusal;
		}

		List<String> offered(String person) {
			String[] parts = person.split(":", 2);
			return engine.offer(definition, view(), parts[0], Set.of(parts[1]))
				.stream()
				.map(offer -> offer.action().name() + " " + offer.peopleSoFar() + "/" + offer.action().people())
				.toList();
		}

		private InstanceView view() {
			return new InstanceView(data, null, starter, state, visit, actions);
		}

		private void save(MoveOutcome outcome) {
			data = outcome.newData() == null ? data : outcome.newData();
			state = outcome.state();
			visit = outcome.visit();
			seenVisit = visit;
		}

	}

	/** The checker accepts this, because the choices do not loop. */
	@Test
	void passesThroughManyChoices() {
		StringBuilder file = new StringBuilder("""
				workflow: sample
				recordType: thing
				start: c1
				fields: { amount: { type: number } }
				states:
				""");
		for (int i = 1; i <= 150; i++) {
			file.append("  c%d: { type: CHOICE, choose: [ { when: \"record.amount < 0\", to: done } ], otherwise: %s }\n"
				.formatted(i, (i < 150) ? "c" + (i + 1) : "done"));
		}
		file.append("  done: { type: END, deliver: false }\n");

		MoveOutcome outcome = new WorkflowEngine().start(
				new WorkflowReader().read(file.toString()), Map.of("amount", 1), null,
				new Starter("user-1", ActorType.PERSON));

		assertEquals("done", outcome.state());
		assertEquals(151, outcome.visit());
	}

}
