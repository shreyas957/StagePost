package com.stagepost.server.definition;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.stagepost.api.ErrorCode;
import com.stagepost.server.ServerIT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Uploading and publishing workflow files.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class PublishingIT extends ServerIT {

	/** Lets the starter alone deliver a record, which gives a warning. */
	private static final String WITH_WARNING = """
			workflow: note
			recordType: note
			start: write
			states:
			  write:
			    type: TASK
			    role: STARTER
			    actions: { send: { to: sent } }
			  sent: { type: END, deliver: true }
			""";

	private String client;

	@BeforeEach
	void register() {
		client = newClient();
	}

	@Test
	void anOwnerUploadsAndAnotherPersonPublishes() {
		Answer draft = upload(OWNER, client, "beneficiary-change", workflowFile("beneficiary-change")).ok();
		assertThat(draft.status()).isEqualTo(201);
		assertThat(draft.text("status")).isEqualTo("DRAFT");
		assertThat(draft.body().path("version").asInt()).isEqualTo(1);
		start(client, startRequest("beneficiary-change", "B-1", Map.of())).refused(ErrorCode.WORKFLOW_NOT_FOUND);

		publish(OWNER, "beneficiary-change", 1, null).refused(ErrorCode.NOT_PERMITTED);
		publish("olga:OWNER,STAGEPOST_ADMIN", "beneficiary-change", 1, null).refused(ErrorCode.NOT_PERMITTED);
		assertThat(publish(ADMIN, "beneficiary-change", 1, null).ok().text("status")).isEqualTo("PUBLISHED");
		start(client, startRequest("beneficiary-change", "B-1", Map.of())).ok();
		publish(ADMIN, "beneficiary-change", 1, null).refused(ErrorCode.INVALID_STATUS);
		publish(ADMIN, "beneficiary-change", 7, null).refused(ErrorCode.NOT_FOUND);
	}

	@Test
	void onlyTheOwnerUploads() {
		for (String caller : List.of(ADMIN, "x:OTHER_OWNER", "@" + client)) {
			upload(caller, client, "beneficiary-change", workflowFile("beneficiary-change"))
				.refused(ErrorCode.NOT_PERMITTED);
		}
		upload(OWNER, "no-such-client", "beneficiary-change", workflowFile("beneficiary-change"))
			.refused(ErrorCode.NOT_PERMITTED);
	}

	@Test
	void allProblemsComeBackTogether() {
		Answer wrongSettings = upload(OWNER, client, "beneficiary-change", workflowFile("beneficiary-change")
			.replace("notBy:", "notby:")
			.replace("deliver: false", "deliver: maybe"));
		assertThat(wrongSettings.refused(ErrorCode.INVALID_WORKFLOW).status()).isEqualTo(422);
		assertThat(wrongSettings.body().path("problems").size()).isEqualTo(2);

		Answer wrongPaths = upload(OWNER, client, "beneficiary-change", workflowFile("beneficiary-change")
			.replace("to: approved", "to: nowhere")
			.replace("[STARTER]", "[nobody]"));
		assertThat(texts(wrongPaths.refused(ErrorCode.INVALID_WORKFLOW).body().path("problems"), "line"))
			.containsExactly("5", "10");
	}

	@Test
	void warningsNeedAReason() {
		assertThat(upload(OWNER, client, "note", WITH_WARNING).ok().body().path("warnings").size()).isEqualTo(1);
		assertThat(publish(ADMIN, "note", 1, null).refused(ErrorCode.WARNINGS_NOT_ACCEPTED).body().path("problems").size())
			.isEqualTo(1);
		publish(ADMIN, "note", 1, " ").refused(ErrorCode.WARNINGS_NOT_ACCEPTED);
		publish(ADMIN, "note", 1, "Notes need no check").ok();
		assertThat(jdbc.sql("select warnings_reason from workflow_version where published_by = 'ada' and workflow_key = 'note'")
			.query(String.class).single()).isEqualTo("Notes need no check");
	}

	@Test
	void anOlderDraftCannotReplaceANewerVersion() {
		upload(OWNER, client, "beneficiary-change", workflowFile("beneficiary-change")).ok();
		assertThat(publish(client, "beneficiary-change", workflowFile("beneficiary-change"))).isEqualTo(2);
		publish(ADMIN, "beneficiary-change", 1, null).refused(ErrorCode.INVALID_STATUS);
	}

	@Test
	void runningInstancesKeepTheirVersion() {
		publish(client, "loan-application", workflowFile("loan-application"));
		UUID old = startLoan(client, 1000);
		publish(client, "loan-application", workflowFile("loan-application").replace("accept:", "agree:"));
		UUID young = startLoan(client, 1000);

		act("ben:LOAN_OFFICER", young, 1, "accept").refused(ErrorCode.UNKNOWN_ACTION);
		act("ben:LOAN_OFFICER", young, 1, "agree").ok();
		assertThat(texts(get("ben:LOAN_OFFICER", "/inbox").body(), "instanceId")).contains(old.toString());
		act("ben:LOAN_OFFICER", old, 1, "accept").ok();
		act("cleo:CREDIT_ANALYST", old, 2, "done", Map.of("riskScore", 1), null).ok();
		assertThat(act("mia:LOAN_MANAGER", old, 4, "approve").ok().text("status")).isEqualTo("DELIVERING");
	}

	private Answer publish(String who, String workflow, int version, String reason) {
		return post(who, "/clients/" + client + "/workflows/" + workflow + "/versions/" + version + "/publish",
				(reason != null) ? Map.of("warningsReason", reason) : null);
	}

	@Test
	void textThatPostgresCannotStoreIsRefusedInAReason() {
		int version = upload(OWNER, client, "beneficiary-change",
				workflowFile("beneficiary-change").replace("notBy: [STARTER]", "")).ok().body().path("version").asInt();
		send(HttpMethod.POST, ADMIN,
				"/clients/" + client + "/workflows/beneficiary-change/versions/" + version + "/publish",
				MediaType.APPLICATION_JSON, "{\"warningsReason\":\"a\\ud800\"}", Map.of())
			.refused(ErrorCode.INVALID_DATA);
	}

	@Test
	void namesOutsideEnglishStayAsWritten() {
		publish(client, "beneficiary-change",
				workflowFile("beneficiary-change").replace("PAYMENTS_CHECKER", "प्रबंधक_é"));
		UUID id = startBeneficiary(client);
		assertThat(get("officer-a", "/instances/" + id).status()).isEqualTo(200);
		assertThat(jdbc.sql("select yaml from workflow_version order by id desc limit 1").query(String.class).single())
			.contains("प्रबंधक_é");
	}

	/** An admin never sees record data, so the admin role cannot also be the role of a state. */
	@Test
	void theAdminRoleCannotActInAState() {
		String yaml = workflowFile("beneficiary-change").replace("PAYMENTS_CHECKER", "STAGEPOST_ADMIN");
		Answer answer = upload(OWNER, client, "beneficiary-change", yaml).refused(ErrorCode.INVALID_WORKFLOW);
		assertThat(answer.body().path("problems").size()).isEqualTo(1);
		assertThat(answer.body().path("problems").path(0).path("line").asInt()).isEqualTo(5);
	}

}
