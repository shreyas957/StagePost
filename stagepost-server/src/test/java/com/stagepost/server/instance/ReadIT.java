package com.stagepost.server.instance;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.stagepost.api.ErrorCode;
import com.stagepost.server.ServerIT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Who may see an instance, and what they are told they can do.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class ReadIT extends ServerIT {

	private String client;

	private UUID id;

	@BeforeEach
	void startLoan() {
		client = newClient("loan-application");
		id = startLoan(client, 620000);
	}

	@Test
	void theTeamTheStarterAndPeopleWithARoleSeeTheData() {
		for (String caller : List.of("@" + client, "officer-a", "ben:LOAN_OFFICER", "dana:LOAN_COMMITTEE")) {
			Answer answer = get(caller, "/instances/" + id).ok();
			assertThat(answer.body().path("data").path("amount").asInt()).isEqualTo(620000);
			assertThat(answer.text("starterId")).isEqualTo("officer-a");
			assertThat(get(caller, "/instances/" + id + "/history").ok().body().path("revisions").size()).isEqualTo(1);
		}
	}

	@Test
	void everyoneElseGetsTheSameAnswerAsForAnUnknownId() {
		String unknown = get("ben:LOAN_OFFICER", "/instances/" + UUID.randomUUID()).refused(ErrorCode.NOT_FOUND)
			.text("detail");
		for (String caller : List.of("nobody", ADMIN, OWNER, "x:loan_officer", "x:STARTER", "@" + newClient(),
				"carl:PAYMENTS_CHECKER")) {
			Answer answer = get(caller, "/instances/" + id).refused(ErrorCode.NOT_FOUND);
			assertThat(answer.status()).isEqualTo(404);
			assertThat(answer.text("detail")).isEqualTo(unknown);
			get(caller, "/instances/" + id + "/history").refused(ErrorCode.NOT_FOUND);
			act(caller, id, 1, "accept").refused(ErrorCode.NOT_FOUND);
			post(caller, "/instances/" + id + "/cancel", null).refused(ErrorCode.NOT_FOUND);
		}
	}

	@Test
	void showsOnlyActionsTheCallerCanTake() {
		Answer officer = get("ben:LOAN_OFFICER", "/instances/" + id);
		assertThat(texts(officer.body().path("availableActions"), "name")).containsExactly("accept", "ask", "decline");
		assertThat(officer.body().path("availableActions").get(1).path("commentRequired").asBoolean()).isTrue();
		for (String caller : List.of("@" + client, "officer-a:LOAN_OFFICER", "cleo:CREDIT_ANALYST")) {
			assertThat(get(caller, "/instances/" + id).body().path("availableActions").size()).isZero();
		}

		act("ben:LOAN_OFFICER", id, 1, "accept").ok();
		Answer analyst = get("cleo:CREDIT_ANALYST", "/instances/" + id);
		assertThat(analyst.body().path("editableFields").toString()).isEqualTo("[\"riskScore\"]");
		assertThat(analyst.body().path("availableActions").get(0).path("requires").toString())
			.isEqualTo("[\"riskScore\"]");

		act("cleo:CREDIT_ANALYST", id, 2, "done", Map.of("riskScore", 42), null).ok();
		act("dana:LOAN_COMMITTEE", id, 4, "approve").ok();
		Answer second = get("eli:LOAN_COMMITTEE", "/instances/" + id);
		assertThat(second.body().path("availableActions").get(0).path("people").asInt()).isEqualTo(2);
		assertThat(second.body().path("availableActions").get(0).path("peopleSoFar").asInt()).isEqualTo(1);
	}

	@Test
	void aBrokenIdIsABadRequest() {
		get("officer-a", "/instances/not-an-id").refused(ErrorCode.BAD_REQUEST);
	}

}
