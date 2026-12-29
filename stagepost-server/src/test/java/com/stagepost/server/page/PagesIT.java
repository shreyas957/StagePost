package com.stagepost.server.page;

import java.io.UnsupportedEncodingException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.stagepost.server.ServerIT;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

/**
 * The pages as a browser gets them, with people from the test headers.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class PagesIT extends ServerIT {

	private static final String BEN = "ben:LOAN_OFFICER";

	private static final String CLEO = "cleo:CREDIT_ANALYST";

	private static final String RITA = "rita:REVIEWER";

	/** A page with what the browser would show and where it was sent. */
	record Page(int status, String html, String location) {

		Page shows(String... texts) {
			assertThat(status).isEqualTo(200);
			assertThat(html).contains(texts);
			return this;
		}

		Page hides(String... texts) {
			assertThat(html).doesNotContain(texts);
			return this;
		}

		List<String> buttons() {
			return Pattern.compile("name=\"action\" value=\"([^\"]+)\"").matcher(html).results().map(found -> found.group(1))
				.toList();
		}

		String hidden(String name) {
			Matcher input = Pattern.compile("name=\"" + name + "\" value=\"([^\"]*)\"").matcher(html);
			assertThat(input.find()).isTrue();
			return input.group(1);
		}

	}

	@Test
	void theInboxListsWhatAPersonCanActOnWithoutRecordData() {
		String client = newClient("loan-application");
		UUID id = startLoan(client, 987654);
		String link = "/records/" + id;
		open(BEN, "/inbox").shows(link, "loan-application", "document-check").hides("987654");
		open("officer-a:LOAN_OFFICER", "/inbox").hides(link);
		open(CLEO, "/inbox").hides(link);
		assertThat(open(BEN, "/").location()).isEqualTo("/inbox");
	}

	@Test
	void aFailedDeliveryIsOnlyInTheInboxOfPeopleWhoMayRetryIt() {
		UUID id = failed("BAD_DATA");
		String link = "/records/" + id;
		open("carl:PAYMENTS_CHECKER", "/inbox").shows(link, "DELIVERY_FAILED", "BAD_DATA");
		for (String other : List.of("officer-a:PAYMENTS_CHECKER", ADMIN, BEN)) {
			open(other, "/inbox").hides(link);
		}
		open("officer-a:PAYMENTS_CHECKER", link).shows("DELIVERY_FAILED").hides("Send again", "Give up");
		open("carl:PAYMENTS_CHECKER", link).shows("Send again", "Give up");

		submit("carl:PAYMENTS_CHECKER", link + "/retry", Map.of());
		open("carl:PAYMENTS_CHECKER", link).shows("DELIVERING").hides("Send again");
	}

	@Test
	void withoutAnAnswerFromTheTeamThereIsNoButtonToGiveUp() {
		UUID id = failed("NO_ACK");
		open("carl:PAYMENTS_CHECKER", "/records/" + id).shows("Send again").hides("Give up");
		assertThat(submit("carl:PAYMENTS_CHECKER", "/records/" + id + "/close", Map.of()).status()).isEqualTo(409);
	}

	@Test
	void myRecordsListsOnlyWhatIStartedAndLetsMeCancel() {
		String client = newClient("loan-application");
		UUID id = startLoan(client, 987654);
		String link = "/records/" + id;
		open("officer-a", "/records").shows(link, link + "/cancel").hides("987654");
		open(BEN, "/records").hides(link);

		assertThat(submit(BEN, link + "/cancel", Map.of()).status()).isEqualTo(403);
		assertThat(submit("officer-a", link + "/cancel", Map.of()).location()).isEqualTo(link);
		open("officer-a", "/records").shows(link, "CANCELLED").hides(link + "/cancel");
	}

	@Test
	void aWorkflowThePagesHaveNeverSeen() {
		String client = newClient("purchase-request");
		UUID id = start(client, startRequest("purchase-request", "P-1",
				Map.of("amount", 1200, "supplier", "ACME <b>", "neededBy", "2027-01-31"))).ok().instanceId();
		String link = "/records/" + id;

		Page page = open(RITA, link).shows("name=\"field.budget\"", "type=\"date\" name=\"field.neededBy\"",
				"value=\"2027-01-31\"", "Needed for: forward", "ACME &lt;b&gt;", "Hidden. Open to see");
		page.hides("field.amount", "field.supplier", "ACME <b>");
		assertThat(page.buttons()).containsExactly("forward", "ask", "no");
		assertThat(open("bo:BOARD", link).buttons()).isEmpty();
		assertThat(open("officer-a:REVIEWER", link).buttons()).isEmpty();

		act(RITA, link, "ask", Map.of(), "Which <i>supplier</i>?");
		open("officer-a", link).shows("Which &lt;i&gt;supplier&lt;/i&gt;?",
				"inputmode=\"decimal\" autocomplete=\"off\" name=\"field.amount\"", "name=\"field.supplier\"");
		act("officer-a", link, "resubmit", Map.of("amount", "900.50"), "");
		assertThat(get(RITA, "/instances/" + id).body().path("data").toString()).contains("900.50", "ACME <b>");
		open(RITA, link).shows("<span>amount</span>", "became");
	}

	@Test
	void aRefusalKeepsWhatThePersonTyped() {
		UUID id = startLoan(newClient("loan-application"), 1000);
		String link = "/records/" + id;
		Page noComment = act(BEN, link, "ask", Map.of(), "");
		assertThat(noComment.status()).isEqualTo(422);
		assertThat(noComment.html()).contains("role=\"alert\"");
		act(BEN, link, "accept", Map.of(), "");

		Page wrongNumber = act(CLEO, link, "done", Map.of("riskScore", "4x2"), "My comment");
		assertThat(wrongNumber.status()).isEqualTo(422);
		assertThat(wrongNumber.html()).contains("riskScore must be a number", "value=\"4x2\"", "My comment");
		Page missing = act(CLEO, link, "done", Map.of("riskScore", ""), "");
		assertThat(missing.status()).isEqualTo(422);

		assertThat(act(CLEO, link, "done", Map.of("riskScore", "42"), "").location()).isEqualTo(link);
		assertThat(get(CLEO, "/instances/" + id).text("state")).isEqualTo("manager-approval");
	}

	@Test
	void anOldPageCannotActOnANewState() {
		UUID id = startLoan(newClient("loan-application"), 1000);
		String link = "/records/" + id;
		Page old = open(BEN, link);
		act(BEN, link, "accept", Map.of(), "");
		Map<String, String> again = Map.of("visit", old.hidden("visit"), "revision", old.hidden("revision"), "action",
				"accept", "comment", "typed");
		Page refused = submit(BEN, link + "/act", again);
		assertThat(refused.status()).isEqualTo(409);
		assertThat(refused.html()).contains("role=\"alert\"", "credit-review").doesNotContain("typed");
	}

	@Test
	void oldAndNewStandSideBySide() {
		Map<String, Object> request = startRequest("beneficiary-change", "B-1", Map.of("name", "Ann", "iban", "DE02"));
		request.put("baseVersion", "1");
		request.put("previousData", Map.of("name", "Ann", "iban", "DE01"));
		request.put("pageUrl", "https://team.example.com/b/1");
		UUID id = start(newClient("beneficiary-change"), request).ok().instanceId();
		Page page = open("carl:PAYMENTS_CHECKER", "/records/" + id).shows("Before", "After", "DE01", "DE02",
				"href=\"https://team.example.com/b/1\"");
		assertThat(page.html().split("class=\"changed\"")).hasSize(2);

		owner().sql("update client_service set page_url_host = 'other.example.com' where page_url_host = 'team.example.com'")
			.update();
		open("carl:PAYMENTS_CHECKER", "/records/" + id).hides("href=\"https://team.example.com");
	}

	@Test
	void unknownAndForeignRecordsLookTheSame() {
		UUID id = startLoan(newClient("loan-application"), 1000);
		Page foreign = open("nobody", "/records/" + id);
		assertThat(foreign.status()).isEqualTo(404);
		Page unknown = open("nobody", "/records/" + UUID.randomUUID());
		String token = "name=\"_csrf\" value=\"[^\"]+";
		assertThat(foreign.html().replaceAll(token, "")).contains("Not found")
			.isEqualTo(unknown.html().replaceAll(token, ""));
		assertThat(open("nobody", "/records/abc").status()).isEqualTo(404);
		assertThat(open(ADMIN, "/records/" + id).status()).isEqualTo(404);
	}

	@Test
	void theStatusPageHasNoRecordData() {
		String client = newClient("loan-application");
		UUID id = start(client, startRequest("loan-application", "KEY-77",
				Map.of("amount", 987654, "country", "ZZTOP"))).ok().instanceId();
		act(BEN, id, 1, "decline", Map.of(), "a private comment").ok();
		for (String caller : List.of(ADMIN, OWNER)) {
			open(caller, "/status").shows(id.toString(), "loan-application", "declined", "CLOSED")
				.hides("987654", "ZZTOP", "KEY-77", "a private comment");
		}
		assertThat(open(BEN, "/status").status()).isEqualTo(403);
		open(BEN, "/inbox").hides("href=\"/status\"", "href=\"/workflows\"");
		post(ADMIN, "/clients", Map.of("clientKey", "foreign-" + client, "oauthClientId", "foreign-" + client,
				"ownerRole", "OTHER_OWNER")).ok();
		open("otto:OTHER_OWNER", "/status").hides(id.toString());
	}

	@Test
	void aWorkflowIsUploadedAndPublished() {
		String client = newClient();
		String form = "/workflows/" + client + "/new";
		String broken = workflowFile("loan-application").replace("to: declined", "to: nowhere");
		Page refused = submit(OWNER, form, Map.of("workflow", "loan-application", "yaml", broken));
		assertThat(refused.status()).isEqualTo(422);
		assertThat(refused.html()).contains("<li>Line ", "to: nowhere");

		String windows = workflowFile("loan-application").replace("\n", "\r\n");
		String version = submit(OWNER, form, Map.of("workflow", "loan-application", "yaml", windows)).location();
		assertThat(version).isEqualTo("/workflows/" + client + "/loan-application/1");
		open(OWNER, version).shows("DRAFT", "riskScore: { type: number }")
			.hides(">Publish<");
		assertThat(submit(OWNER, version + "/publish", Map.of()).status()).isEqualTo(403);

		open(ADMIN, version).shows(">Publish<");
		assertThat(submit(ADMIN, version + "/publish", Map.of()).location()).isEqualTo(version);
		open(OWNER, "/workflows").shows("loan-application", "PUBLISHED");
		assertThat(jdbc.sql("select yaml from workflow_version where workflow_key = 'loan-application' and version = 1 "
				+ "and client_service_id = (select id from client_service where client_key = :key)")
			.param("key", client)
			.query(String.class)
			.single()).isEqualTo(workflowFile("loan-application"));
		open(OWNER, form + "?workflow=loan-application&version=1").shows("riskScore: { type: number }");
		startLoan(client, 1000);
	}

	@Test
	void warningsNeedAReason() {
		String client = newClient();
		String warned = """
				workflow: small
				recordType: thing
				start: check
				states:
				  check:
				    type: TASK
				    role: CHECKER
				    actions:
				      approve: { to: done }
				  done: { type: END, deliver: true }
				""";
		String version = submit(OWNER, "/workflows/" + client + "/new", Map.of("workflow", "small", "yaml", warned))
			.location();
		open(ADMIN, version).shows("Warnings", "<li>Line ", "name=\"warningsReason\"");
		assertThat(submit(ADMIN, version + "/publish", Map.of("warningsReason", " ")).status()).isEqualTo(422);
		submit(ADMIN, version + "/publish", Map.of("warningsReason", "Only a trial"));
		open(ADMIN, version).shows("PUBLISHED", "Accepted because: Only a trial");
	}

	@Test
	void workflowsOfOthersStayHidden() {
		String client = newClient("loan-application");
		assertThat(open(BEN, "/workflows").status()).isEqualTo(403);
		assertThat(open(BEN, "/workflows/" + client + "/loan-application/1").status()).isEqualTo(404);
		assertThat(submit(BEN, "/workflows/" + client + "/new", Map.of("workflow", "x", "yaml", "x")).status())
			.isEqualTo(404);
	}

	@Test
	void anAdminRegistersAnApplication() {
		Map<String, String> form = new HashMap<>(Map.of("clientKey", "from-a-page", "oauthClientId", "from-a-page",
				"ownerRole", "OWNER", "pageUrlHost", ""));
		assertThat(submit(ADMIN, "/workflows/clients", form).location()).isEqualTo("/workflows");
		open(ADMIN, "/workflows").shows("from-a-page");
		assertThat(submit(ADMIN, "/workflows/clients", form).status()).isEqualTo(422);
		form.put("clientKey", "another");
		assertThat(submit(OWNER, "/workflows/clients", form).status()).isEqualTo(403);
	}

	@Test
	void aFormWithoutTheCsrfTokenIsRefused() {
		UUID id = startLoan(newClient("loan-application"), 1000);
		MockMvcTester.MockMvcRequestBuilder request = mvc.post().uri("/records/" + id + "/cancel");
		assertThat(exchange(request, "officer-a").status()).isEqualTo(403);
	}

	private UUID failed(String errorCode) {
		UUID id = startBeneficiary(newClient("beneficiary-change"));
		act("carl:PAYMENTS_CHECKER", id, 1, "approve").ok();
		owner().sql("update workflow_instance set status = 'DELIVERY_FAILED', error_code = :code where id = :id")
			.param("code", errorCode)
			.param("id", id)
			.update();
		return id;
	}

	/** Fills in the page's form and presses a button, as a browser would. */
	private Page act(String who, String link, String action, Map<String, String> fields, String comment) {
		Page page = open(who, link);
		Map<String, String> form = new HashMap<>(Map.of("visit", page.hidden("visit"), "revision",
				page.hidden("revision"), "action", action, "comment", comment));
		fields.forEach((name, value) -> {
			assertThat(page.html()).contains("name=\"field." + name + "\"");
			form.put("field." + name, value);
		});
		return submit(who, link + "/act", form);
	}

	private Page open(String who, String path) {
		return exchange(mvc.get().uri(path), who);
	}

	private Page submit(String who, String path, Map<String, String> form) {
		MockMvcTester.MockMvcRequestBuilder request = mvc.method(HttpMethod.POST).uri(path).with(csrf());
		form.forEach(request::param);
		return exchange(request, who);
	}

	private static Page exchange(MockMvcTester.MockMvcRequestBuilder request, String who) {
		String[] parts = who.split(":", 2);
		MvcTestResult result = request.accept(MediaType.TEXT_HTML)
			.header("X-Dev-User", parts[0])
			.header("X-Dev-Roles", (parts.length > 1) ? parts[1] : "")
			.exchange();
		try {
			return new Page(result.getResponse().getStatus(), result.getResponse().getContentAsString(),
					result.getResponse().getRedirectedUrl());
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

	/** The browser counts a line break as one character but sends two. */
	@Test
	void aCommentOf2000CharactersMayHaveLineBreaks() {
		UUID id = startLoan(newClient("loan-application"), 1000);
		String comment = "123456789\n".repeat(200);
		assertThat(act(BEN, "/records/" + id, "ask", Map.of(), comment.replace("\n", "\r\n")).status()).isEqualTo(302);
		assertThat(jdbc.sql("select comment from state_action where instance_id = :id")
			.param("id", id)
			.query(String.class)
			.single()).isEqualTo(comment);
	}

	@Test
	void aFieldThatNobodyTouchedStaysAsItWas() {
		UUID id = start(newClient("purchase-request"), startRequest("purchase-request", "P-1",
				Map.of("amount", 1200, "supplier", "ACME\rStreet 1", "neededBy", "2027-01-31"))).ok().instanceId();
		act(RITA, "/records/" + id, "ask", Map.of(), "Why?");
		act("officer-a", "/records/" + id, "resubmit", Map.of("supplier", "ACME\r\nStreet 1"), "");
		assertThat(get("officer-a", "/instances/" + id).body().path("revision").asInt()).isEqualTo(1);
	}

}
