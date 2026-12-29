package com.stagepost.server.instance;

import java.math.BigDecimal;
import java.net.URI;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.stagepost.api.ErrorCode;
import com.stagepost.server.ServerIT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starting instances, and everything a start must refuse.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class StartIT extends ServerIT {

	private static final Map<String, Object> LOAN = Map.of("amount", 620000, "country", "SG");

	private String client;

	@BeforeEach
	void register() {
		client = newClient("loan-application");
	}

	@Test
	void startsInTheFirstState() {
		Answer answer = start(client, startRequest("loan-application", "L-1", LOAN));
		assertThat(answer.status()).isEqualTo(201);
		assertThat(answer.text("status")).isEqualTo("RUNNING");
		assertThat(answer.text("state")).isEqualTo("document-check");
		assertThat(answer.body().path("visit").asInt()).isEqualTo(1);
		assertThat(answer.body().path("revision").asInt()).isEqualTo(1);
	}

	@Test
	void amountsStayExact() {
		Map<String, Object> data = Map.of("amount", new BigDecimal("12345678901234567890.10"), "country", "SG", "nested",
				Map.of("rate", new BigDecimal("0.1000000000000000055")));
		UUID id = start(client, startRequest("loan-application", "L-1", data)).ok().instanceId();

		String stored = jdbc.sql("select data::text from instance_revision where instance_id = :id").param("id", id)
			.query(String.class).single();
		assertThat(stored).contains("12345678901234567890.10", "0.1000000000000000055");
		assertThat(get("@" + client, "/instances/" + id).body().path("data").path("amount").decimalValue())
			.isEqualTo(new BigDecimal("12345678901234567890.10"));
	}

	@Test
	void refusesMissingAndWrongFieldsWithoutShowingValues() {
		Answer missing = start(client, startRequest("loan-application", "L-1", Map.of("amount", 5)));
		assertThat(missing.refused(ErrorCode.INVALID_DATA).status()).isEqualTo(422);
		assertThat(missing.body().path("fields").toString()).isEqualTo("[\"country\"]");

		Answer wrong = start(client, startRequest("loan-application", "L-1", Map.of("amount", "secret", "country", "SG")));
		assertThat(wrong.refused(ErrorCode.INVALID_DATA).body().toString()).contains("amount").doesNotContain("secret");
		assertNothingSaved();
	}

	@Test
	void refusesLargeRecords() {
		Map<String, Object> data = new HashMap<>(LOAN);
		data.put("text", "x".repeat(256 * 1024));
		assertThat(start(client, startRequest("loan-application", "L-1", data)).refused(ErrorCode.DATA_TOO_LARGE)
			.status()).isEqualTo(413);

		Map<String, Object> request = startRequest("loan-application", "L-1", LOAN);
		request.put("previousData", Map.of("text", "x".repeat(256 * 1024)));
		start(client, request).refused(ErrorCode.DATA_TOO_LARGE);

		data.put("text", "x".repeat(5 * 1024 * 1024));
		start(client, startRequest("loan-application", "L-1", data)).refused(ErrorCode.DATA_TOO_LARGE);
	}

	@Test
	void refusesWhatPostgresCannotStore() {
		for (Object value : List.of("a\0b", List.of(Map.of("x", "\0")), new BigDecimal("1e99999"))) {
			Map<String, Object> data = new HashMap<>(LOAN);
			data.put("extra", value);
			start(client, startRequest("loan-application", "L-1", data)).refused(ErrorCode.INVALID_DATA);
		}
		String halfAPair = mapper.writeValueAsString(startRequest("loan-application", "L-1",
				Map.of("amount", 1, "country", "SG", "extra", "HALF"))).replace("HALF", "\\ud800");
		send(HttpMethod.POST, "@" + client, "/instances", MediaType.APPLICATION_JSON, halfAPair,
				Map.of("Idempotency-Key", "key")).refused(ErrorCode.INVALID_DATA);
		assertNothingSaved();
	}

	@ParameterizedTest
	@ValueSource(strings = { "http://team.example.com/1", "https://evil.example.com/1", "https://team.example.com.evil.com/",
			"https://team.example.com@evil.com/", "https://user@team.example.com/", "https://team.example.com:444/",
			"javascript:alert(1)", "//team.example.com/1", "not a link" })
	void refusesPageLinksToOtherPlaces(String pageUrl) {
		Map<String, Object> request = startRequest("loan-application", "L-1", LOAN);
		request.put("pageUrl", pageUrl);
		start(client, request).refused(ErrorCode.INVALID_DATA);
	}

	@Test
	void acceptsAPageLinkToTheRegisteredHost() {
		Map<String, Object> request = startRequest("loan-application", "L-1", LOAN);
		request.put("pageUrl", "https://team.example.com/loans/1");
		UUID id = start(client, request).ok().instanceId();
		assertThat(get("officer-a", "/instances/" + id).text("pageUrl")).isEqualTo("https://team.example.com/loans/1");
	}

	@Test
	void theSameRequestGivesTheSameInstance() {
		Map<String, Object> request = startRequest("loan-application", "L-1", LOAN);
		UUID id = start(client, "key-1", request).ok().instanceId();
		act("ben:LOAN_OFFICER", id, 1, "accept").ok();

		Answer again = start(client, "key-1", request);

		assertThat(again.status()).isEqualTo(200);
		assertThat(again.instanceId()).isEqualTo(id);
		assertThat(again.text("state")).isEqualTo("credit-review");
	}

	@Test
	void refusesTheSameKeyWithOtherData() {
		start(client, "key-1", startRequest("loan-application", "L-1", LOAN)).ok();
		Answer other = start(client, "key-1",
				startRequest("loan-application", "L-1", Map.of("amount", 1, "country", "SG")));
		assertThat(other.refused(ErrorCode.IDEMPOTENCY_KEY_REUSED).status()).isEqualTo(409);
	}

	@Test
	void refusesASecondOpenInstanceAndNamesTheFirst() {
		UUID id = start(client, startRequest("loan-application", "L-1", LOAN)).ok().instanceId();
		Answer second = start(client, startRequest("loan-application", "L-1", LOAN));
		assertThat(second.refused(ErrorCode.OPEN_INSTANCE_EXISTS).instanceId()).isEqualTo(id);

		post("officer-a", "/instances/" + id + "/cancel", null).ok();
		start(client, startRequest("loan-application", "L-1", LOAN)).ok();
	}

	@Test
	void anotherTeamCanUseTheSameRecordKeyAndIdempotencyKey() {
		start(client, "key-1", startRequest("loan-application", "L-1", LOAN)).ok();
		start(newClient("loan-application"), "key-1", startRequest("loan-application", "L-1", LOAN)).ok();
	}

	@Test
	void twoStartsAtTheSameMoment() throws Exception {
		Map<String, Object> request = startRequest("loan-application", "L-1", LOAN);
		List<Answer> same = atTheSameMoment(() -> start(client, "key-1", request), () -> start(client, "key-1", request));
		assertThat(same).extracting(Answer::status).containsExactlyInAnyOrder(200, 201);
		assertThat(same.get(0).instanceId()).isEqualTo(same.get(1).instanceId());

		Map<String, Object> other = startRequest("loan-application", "L-2", LOAN);
		List<Answer> different = atTheSameMoment(() -> start(client, "key-2", other), () -> start(client, "key-3", other));
		assertThat(different).extracting(Answer::status).containsExactlyInAnyOrder(201, 409);
	}

	@Test
	void refusesIncompleteRequests() {
		for (String field : List.of("workflow", "recordKey", "starterId", "data")) {
			Map<String, Object> request = startRequest("loan-application", "L-1", LOAN);
			request.remove(field);
			start(client, request).refused(ErrorCode.BAD_REQUEST);
		}
		post("@" + client, "/instances", startRequest("loan-application", "L-1", LOAN)).refused(ErrorCode.BAD_REQUEST);
		start(client, "k".repeat(101), startRequest("loan-application", "L-1", LOAN)).refused(ErrorCode.BAD_REQUEST);
	}

	@Test
	void refusesUnknownWorkflowsAndCallers() {
		assertThat(start(client, startRequest("other", "L-1", LOAN)).refused(ErrorCode.WORKFLOW_NOT_FOUND).status())
			.isEqualTo(404);
		String withoutWorkflows = newClient();
		start(withoutWorkflows, startRequest("loan-application", "L-1", LOAN)).refused(ErrorCode.WORKFLOW_NOT_FOUND);
		start("never-registered", startRequest("loan-application", "L-1", LOAN)).refused(ErrorCode.NOT_PERMITTED);
	}

	private void assertNothingSaved() {
		assertThat(jdbc.sql("""
				select count(*) from workflow_instance i join client_service c on c.id = i.client_service_id
				where c.client_key = :key
				""").param("key", client).query(Integer.class).single()).isZero();
	}

	static <T> List<T> atTheSameMoment(Callable<T> first, Callable<T> second) throws Exception {
		try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
			var one = threads.submit(first);
			var two = threads.submit(second);
			return List.of(one.get(), two.get());
		}
	}

	/** PostgreSQL gives 1e1000 back with all its digits, and those must still be readable. */
	@ParameterizedTest
	@ValueSource(strings = { "1e1000", "1e999", "-1e999", "1.5e-999", "123.4e-1000", "1e-1000", "1e-999", "-1.2e998" })
	void aHugeNumberIsRefusedOrStaysReadable(String number) {
		String body = """
				{ "workflow": "loan-application", "recordKey": "HUGE", "starterId": "officer-a",
				  "data": { "amount": 1, "country": "SG", "huge": %s } }
				""".formatted(number);
		Answer answer = send(HttpMethod.POST, "@" + client, "/instances", MediaType.APPLICATION_JSON, body,
				Map.of("Idempotency-Key", "huge"));
		if (answer.status() == 201) {
			assertThat(get("officer-a", "/instances/" + answer.instanceId()).status()).isEqualTo(200);
			act("ben:LOAN_OFFICER", answer.instanceId(), 1, "decline", Map.of(), "No").ok();
		}
		else {
			answer.refused(ErrorCode.INVALID_DATA);
		}
	}

	/** A short number can be long when it is stored and sent. */
	@Test
	void theLimitCountsNumbersWrittenOut() {
		Map<String, Object> data = new HashMap<>(Map.of("amount", 1, "country", "SG", "numbers",
				Collections.nCopies(1200, new BigDecimal("1e900"))));
		start(client, startRequest("loan-application", "MANY", data)).refused(ErrorCode.DATA_TOO_LARGE);
	}

	/** The first letter of "api" written in another way gives the same address. */
	@Test
	void theSizeLimitCannotBeAvoidedWithAnotherSpellingOfTheAddress() {
		String body = "{\"workflow\":\"" + "x".repeat(2_000_000) + "\"}";
		assertThat(mvc.post()
			.uri(URI.create("/%61pi/v1/instances"))
			.header("X-Dev-Client", client)
			.header("Idempotency-Key", "k")
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)).hasStatus(413);
	}

}
