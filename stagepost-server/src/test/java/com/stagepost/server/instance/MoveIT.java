package com.stagepost.server.instance;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.stagepost.api.ErrorCode;
import com.stagepost.server.ServerIT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Acting on records, cancelling, history and the inbox, on the real database.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class MoveIT extends ServerIT {

	private static final String BEN = "ben:LOAN_OFFICER";

	private static final String CLEO = "cleo:CREDIT_ANALYST,LOAN_COMMITTEE";

	private static final String DANA = "dana:LOAN_COMMITTEE";

	private static final String ELI = "eli:LOAN_COMMITTEE";

	private String client;

	@BeforeEach
	void register() {
		client = newClient("loan-application");
	}

	/** The table under "Example" in docs/architecture/starts-and-moves.md. */
	@Test
	void aLoanOf620000() {
		UUID id = startLoan(client, 620000);
		act("officer-a:LOAN_OFFICER", id, 1, "accept").refused(ErrorCode.NOT_ALLOWED_HERE);
		act(BEN, id, 1, "accept").ok();
		assertThat(act(CLEO, id, 2, "done", Map.of("riskScore", 42), "Income checked").ok().body())
			.isEqualTo(mapper.readTree("""
					{"instanceId": "%s", "status": "RUNNING", "state": "committee", "visit": 4, "revision": 2}
					""".formatted(id)));
		act(CLEO, id, 4, "approve").refused(ErrorCode.NOT_ALLOWED_HERE);
		assertThat(act(DANA, id, 4, "approve").ok().text("state")).isEqualTo("committee");
		act(DANA, id, 4, "approve").refused(ErrorCode.ALREADY_ACTED);
		Answer end = act(ELI, id, 4, "approve").ok();
		assertThat(end.text("status")).isEqualTo("DELIVERING");
		assertThat(end.text("state")).isEqualTo("approved");
		assertThat(end.body().path("visit").asInt()).isEqualTo(5);

		List<String> payloads = jdbc
			.sql("select payload::text from outbox where instance_id = :id and sent_at is null order by id")
			.param("id", id)
			.query(String.class)
			.list();
		assertThat(payloads).hasSize(2);
		assertThat(mapper.readTree(payloads.get(0)).path("type").asString()).isEqualTo("STATE_ENTERED");
		JsonNode deliver = mapper.readTree(payloads.get(1));
		assertThat(deliver.path("type").asString()).isEqualTo("DELIVER");
		assertThat(deliver.path("attempt").asInt()).isEqualTo(1);
		assertThat(deliver.path("endState").asString()).isEqualTo("approved");
		assertThat(deliver.path("data")).isEqualTo(
				mapper.readTree("{\"amount\": 620000, \"country\": \"SG\", \"product\": \"HOME\", \"riskScore\": 42}"));

		JsonNode history = get("officer-a", "/instances/" + id + "/history").ok().body();
		assertThat(texts(history.path("visits"), "state")).containsExactly("document-check", "credit-review",
				"size-check", "committee", "approved");
		assertThat(texts(history.path("visits").get(3).path("actions"), "actorId")).containsExactly("dana", "eli");
		assertThat(history.path("visits").get(1).path("actions").get(0).path("comment").asString())
			.isEqualTo("Income checked");
		assertThat(history.path("revisions").size()).isEqualTo(2);
		act(ELI, id, 5, "approve").refused(ErrorCode.INVALID_STATUS);
	}

	@Test
	void aDeclinedLoanIsClosedAndTheTeamHearsOfIt() {
		UUID id = startLoan(client, 1000);
		Answer end = act(BEN, id, 1, "decline", Map.of(), "No documents").ok();
		assertThat(end.text("status")).isEqualTo("CLOSED");
		JsonNode ended = mapper.readTree(jdbc.sql("select payload::text from outbox where instance_id = :id")
			.param("id", id)
			.query(String.class)
			.single());
		assertThat(ended.path("type").asString()).isEqualTo("ENDED");
		assertThat(ended.path("status").asString()).isEqualTo("CLOSED");
		assertThat(ended.path("endState").asString()).isEqualTo("declined");
		assertThat(ended.has("data")).isFalse();
	}

	@Test
	void refusalsOfAnAction() {
		UUID id = startLoan(client, 1000);
		assertThat(act(BEN, id, 1, "resubmit").refused(ErrorCode.UNKNOWN_ACTION).status()).isEqualTo(422);
		assertThat(act(CLEO, id, 1, "accept").refused(ErrorCode.ROLE_MISSING).status()).isEqualTo(403);
		act("@" + client, id, 1, "accept").refused(ErrorCode.NOT_PERMITTED);
		act(BEN, id, 1, "ask").refused(ErrorCode.INVALID_DATA);
		act(BEN, id, 1, "ask", Map.of(), "x".repeat(2001)).refused(ErrorCode.INVALID_DATA);
		act(BEN, id, 1, "ask", Map.of(), "a\0b").refused(ErrorCode.INVALID_DATA);
		Answer edit = act(BEN, id, 1, "accept", Map.of("amount", 5), null).refused(ErrorCode.INVALID_DATA);
		assertThat(edit.body().path("fields").toString()).isEqualTo("[\"amount\"]");
		post(BEN, "/instances/" + id + "/actions", Map.of("action", "accept")).refused(ErrorCode.BAD_REQUEST);
		act(BEN, id, 1, "accept").ok();
		assertThat(act(BEN, id, 1, "accept").refused(ErrorCode.STALE_VIEW).status()).isEqualTo(409);
		act(CLEO, id, 2, "done", Map.of("riskScore", "high"), null).refused(ErrorCode.INVALID_DATA);
		act(CLEO, id, 2, "done").refused(ErrorCode.INVALID_DATA);
	}

	@Test
	void aRecordCannotGrowOverTheLimit() {
		publish(client, "loan-application", workflowFile("loan-application").replace("edit: [amount]", "edit: [amount, country]"));
		UUID id = startLoan(client, 1000);
		act(BEN, id, 1, "ask", Map.of(), "Which country?").ok();
		act("officer-a", id, 2, "resubmit", Map.of("country", "x".repeat(300 * 1024)), null)
			.refused(ErrorCode.DATA_TOO_LARGE);
	}

	@Test
	void aConditionThatCannotRunChangesNothing() {
		publish(client, "loan-application",
				workflowFile("loan-application").replace(", requires: [riskScore]", ""));
		UUID id = startLoan(client, 1000);
		act(BEN, id, 1, "accept").ok();
		String before = everything(id);

		Answer refused = act(CLEO, id, 2, "done", Map.of(), "No score");

		assertThat(refused.refused(ErrorCode.CONDITION_FAILED).status()).isEqualTo(422);
		assertThat(everything(id)).isEqualTo(before);
		act(CLEO, id, 2, "done", Map.of("riskScore", 1), null).ok();
	}

	@Test
	void ofTwoPeopleAtTheSameMomentOneMovesTheRecord() throws Exception {
		for (int i = 0; i < 5; i++) {
			UUID id = startLoan(client, 1000);
			List<Answer> answers = StartIT.atTheSameMoment(() -> act(BEN, id, 1, "accept"),
					() -> act("bob:LOAN_OFFICER", id, 1, "accept"));
			assertThat(answers).extracting(Answer::status).containsExactlyInAnyOrder(200, 409);
			answers.stream().filter(answer -> answer.status() == 409).forEach(a -> a.refused(ErrorCode.STALE_VIEW));
			assertThat(get(BEN, "/instances/" + id).body().path("visit").asInt()).isEqualTo(2);
		}
	}

	@Test
	void twoApprovalsAtTheSameMomentAreBothCounted() throws Exception {
		UUID id = startLoan(client, 620000);
		act(BEN, id, 1, "accept").ok();
		act(CLEO, id, 2, "done", Map.of("riskScore", 42), null).ok();
		List<Answer> answers = StartIT.atTheSameMoment(() -> act(DANA, id, 4, "approve"),
				() -> act(ELI, id, 4, "approve"));
		assertThat(answers).extracting(answer -> answer.ok().text("status"))
			.containsExactlyInAnyOrder("RUNNING", "DELIVERING");
	}

	@Test
	void onlyTheStarterCancelsAndOnlyWhileRunning() {
		UUID id = startLoan(client, 1000);
		post(BEN, "/instances/" + id + "/cancel", null).refused(ErrorCode.NOT_PERMITTED);
		post("@" + client, "/instances/" + id + "/cancel", null).refused(ErrorCode.NOT_PERMITTED);
		Answer cancelled = post("officer-a", "/instances/" + id + "/cancel", null).ok();
		assertThat(cancelled.text("status")).isEqualTo("CANCELLED");
		assertThat(cancelled.text("state")).isEqualTo("document-check");
		post("officer-a", "/instances/" + id + "/cancel", null).refused(ErrorCode.INVALID_STATUS);
		act(BEN, id, 1, "accept").refused(ErrorCode.INVALID_STATUS);
		JsonNode ended = mapper.readTree(jdbc.sql("select payload::text from outbox where instance_id = :id")
			.param("id", id).query(String.class).single());
		assertThat(ended.path("status").asString()).isEqualTo("CANCELLED");
		assertThat(ended.path("endState").isNull()).isTrue();
	}

	@Test
	void theInboxShowsOnlyWhatThePersonCanActOn() {
		UUID id = startLoan(client, 620000);
		assertThat(inbox(BEN)).contains(id);
		assertThat(inbox("officer-a:LOAN_OFFICER")).doesNotContain(id);
		assertThat(inbox(CLEO)).doesNotContain(id);

		act(BEN, id, 1, "ask", Map.of(), "Sure?").ok();
		assertThat(inbox("officer-a")).contains(id);
		assertThat(inbox("officer-b")).doesNotContain(id);
		act("officer-a", id, 2, "resubmit").ok();
		act(BEN, id, 3, "accept").ok();
		act(CLEO, id, 4, "done", Map.of("riskScore", 42), null).ok();
		assertThat(inbox(CLEO)).doesNotContain(id);
		assertThat(inbox(DANA)).contains(id);
		act(DANA, id, 6, "approve").ok();
		assertThat(inbox(DANA)).doesNotContain(id);
		assertThat(inbox(ELI)).contains(id);
		act(ELI, id, 6, "approve").ok();
		assertThat(inbox(ELI)).doesNotContain(id);
		get("@" + client, "/inbox").refused(ErrorCode.NOT_PERMITTED);
	}

	@Test
	void listsHoldNoRecordData() {
		startLoan(client, 987654);
		String inbox = get(BEN, "/inbox").ok().body().toString();
		assertThat(inbox).contains("loan-application", "officer-a", "waitingSince").doesNotContain("987654", "HOME");
	}

	private List<UUID> inbox(String who) {
		return get(who, "/inbox").ok().body().valueStream()
			.map(row -> UUID.fromString(row.path("instanceId").asString()))
			.toList();
	}

	private String everything(UUID id) {
		Map<String, Object> rows = new HashMap<>();
		for (String table : List.of("instance_revision", "state_visit", "state_action", "audit_log", "outbox")) {
			rows.put(table, jdbc.sql("select t::text from " + table + " t where instance_id = :id order by 1")
				.param("id", id).query(String.class).list());
		}
		rows.put("workflow_instance", jdbc.sql("select t::text from workflow_instance t where id = :id")
			.param("id", id).query(String.class).list());
		return rows.toString();
	}

	@Test
	void theAuditLogNamesOnlyFieldsThatReallyChanged() {
		String shop = newClient("purchase-request");
		UUID id = start(shop, startRequest("purchase-request", "P-1",
				Map.of("amount", 900, "supplier", "ACME", "neededBy", "2027-01-31"))).ok().instanceId();
		act("rita:REVIEWER", id, 1, "ask", Map.of(), "Which one?").ok();
		act("officer-a", id, 2, "resubmit",
				Map.of("amount", new BigDecimal("900.00"), "supplier", "Other"), null).ok();
		assertThat(jdbc.sql("select details from audit_log where instance_id = :id and event = 'ACTED' order by seq desc limit 1")
			.param("id", id)
			.query(String.class)
			.single()).contains("\"changed\":[\"supplier\"]");
	}

}
