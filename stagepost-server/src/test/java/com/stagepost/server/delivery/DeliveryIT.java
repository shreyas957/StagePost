package com.stagepost.server.delivery;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.stagepost.api.ErrorCode;
import com.stagepost.api.event.Acknowledgement;
import com.stagepost.api.event.DeliveryOutcome;
import com.stagepost.api.event.Topics;
import com.stagepost.server.ServerIT;
import com.stagepost.server.outbox.OutboxPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Acknowledgements, the time limit, retry and close.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class DeliveryIT extends ServerIT {

	private static final String CARL = "carl:PAYMENTS_CHECKER";

	@Autowired
	private DeliveryService deliveries;

	@Autowired
	private AckTimeoutJob timeouts;

	@Autowired
	private OutboxPublisher publisher;

	@Autowired
	private KafkaTemplate<String, String> kafka;

	private String client;

	private UUID id;

	@BeforeEach
	void approveOne() {
		client = newClient("beneficiary-change");
		id = startBeneficiary(client);
		assertThat(act(CARL, id, 1, "approve").ok().text("status")).isEqualTo("DELIVERING");
	}

	/** The table under "Acknowledgements" in docs/architecture/delivery.md. The current attempt is 2. */
	@ParameterizedTest
	@CsvSource({ "DELIVERING, SAVED, 2, DELIVERED,", "DELIVERING, SAVED, 1, DELIVERED,",
			"DELIVERING, CONFLICT, 2, CONFLICT,", "DELIVERING, FAILED, 2, DELIVERY_FAILED, DB_DOWN",
			"DELIVERING, FAILED, 1, DELIVERING,", "DELIVERING, FAILED, 3, DELIVERING,",
			"DELIVERY_FAILED, SAVED, 2, DELIVERED,", "DELIVERY_FAILED, CONFLICT, 1, CONFLICT,",
			"DELIVERY_FAILED, FAILED, 2, DELIVERY_FAILED, DB_DOWN", "DELIVERY_FAILED, FAILED, 1, DELIVERY_FAILED, FIRST" })
	void acknowledgements(String status, DeliveryOutcome outcome, int attempt, String next, String errorCode) {
		acknowledge(DeliveryOutcome.FAILED, 1, "OLD");
		post(CARL, "/instances/" + id + "/retry", null).ok();
		if (status.equals("DELIVERY_FAILED")) {
			acknowledge(DeliveryOutcome.FAILED, 2, "FIRST");
		}

		acknowledge(outcome, attempt, outcome == DeliveryOutcome.FAILED ? "DB_DOWN" : null);

		assertStatus(next, errorCode);
	}

	@ParameterizedTest
	@EnumSource(DeliveryOutcome.class)
	void nothingChangesAfterTheEnd(DeliveryOutcome outcome) {
		acknowledge(DeliveryOutcome.SAVED, 1, null);
		int entries = auditEntries();
		acknowledge(outcome, 1, "LATE");
		assertStatus("DELIVERED", null);
		assertThat(auditEntries()).isEqualTo(entries);

		UUID running = startBeneficiary(client);
		deliveries.acknowledge(client, new Acknowledgement(running, 0, outcome, null));
		assertThat(get("officer-a", "/instances/" + running).text("status")).isEqualTo("RUNNING");
	}

	@Test
	void anErrorCodeIsNeverFreeText() {
		acknowledge(DeliveryOutcome.FAILED, 1, "Customer Smith has no account");
		assertStatus("DELIVERY_FAILED", "UNKNOWN");
	}

	@Test
	void aTeamCannotSendStagePostsOwnCode() {
		acknowledge(DeliveryOutcome.FAILED, 1, "NO_ACK");
		assertStatus("DELIVERY_FAILED", "UNKNOWN");
	}

	@Test
	void acknowledgementsArriveOverKafkaFromTheRightTopicOnly() {
		String saved = "{\"instanceId\": \"" + id + "\", \"attempt\": 1, \"outcome\": \"SAVED\"}";
		String other = newClient("beneficiary-change");
		UUID marker = startBeneficiary(other);
		act(CARL, marker, 1, "approve").ok();
		kafka.send(Topics.acks(other), id.toString(), saved);
		kafka.send(Topics.acks(other), marker.toString(), "not JSON");
		kafka.send(Topics.acks(other), marker.toString(), "{\"outcome\": \"SAVED\"}");
		kafka.send(Topics.acks(other), marker.toString(), "{\"instanceId\": \"" + marker + "\", \"outcome\": \"EATEN\"}");
		for (int i = 0; i < 20; i++) {
			// Without a key this reaches every partition, so the messages above are read before it
			kafka.send(Topics.acks(other), i % 3, null, saved.replace(id.toString(), marker.toString()));
		}
		await().atMost(Duration.ofSeconds(30))
			.until(() -> get("officer-a", "/instances/" + marker).text("status").equals("DELIVERED"));
		assertStatus("DELIVERING", null);

		kafka.send(Topics.acks(client), id.toString(), saved);
		await().atMost(Duration.ofSeconds(30))
			.untilAsserted(() -> assertStatus("DELIVERED", null));
	}

	@Test
	void noAcknowledgementAndThenALateOne() {
		publisher.publish();
		sentMinutesAgo(14);
		timeouts.run();
		assertStatus("DELIVERING", null);

		sentMinutesAgo(16);
		timeouts.run();
		assertStatus("DELIVERY_FAILED", "NO_ACK");
		post(CARL, "/instances/" + id + "/close", null).refused(ErrorCode.INVALID_STATUS);

		acknowledge(DeliveryOutcome.SAVED, 1, null);
		assertStatus("DELIVERED", null);
	}

	@Test
	void aLateFailureAfterNoAcknowledgementAllowsClosing() {
		publisher.publish();
		sentMinutesAgo(16);
		timeouts.run();
		acknowledge(DeliveryOutcome.FAILED, 1, "DB_DOWN");
		assertStatus("DELIVERY_FAILED", "DB_DOWN");
		post(CARL, "/instances/" + id + "/close", null).ok();
	}

	@Test
	void anEventThatWasNotSentDoesNotTimeOut() {
		assertThat(jdbc.sql("select delivery_sent_at is null from workflow_instance where id = :id").param("id", id)
			.query(Boolean.class).single()).isTrue();
		timeouts.run();
		assertStatus("DELIVERING", null);
	}

	@Test
	void retrySendsTheSameRecordAgain() {
		String retry = "/instances/" + id + "/retry";
		post(CARL, retry, null).refused(ErrorCode.INVALID_STATUS);
		acknowledge(DeliveryOutcome.FAILED, 1, "DB_DOWN");
		for (String starter : List.of("officer-a", "officer-a:PAYMENTS_CHECKER")) {
			assertThat(post(starter, retry, null).refused(ErrorCode.NOT_ALLOWED_HERE).status()).isEqualTo(403);
		}
		post(ADMIN, retry, null).refused(ErrorCode.NOT_FOUND);
		post(OWNER, retry, null).refused(ErrorCode.NOT_FOUND);
		post("@" + client, retry, null).refused(ErrorCode.NOT_PERMITTED);
		assertThat(texts(get(CARL, "/inbox").body(), "instanceId")).contains(id.toString());
		assertThat(texts(get("officer-a:PAYMENTS_CHECKER", "/inbox").body(), "instanceId")).doesNotContain(id.toString());

		assertThat(post(CARL, retry, null).ok().text("status")).isEqualTo("DELIVERING");

		assertStatus("DELIVERING", null);
		List<String> payloads = jdbc.sql("""
				select (payload - 'eventId' - 'attempt')::text from outbox where instance_id = :id order by id
				""").param("id", id).query(String.class).list();
		assertThat(payloads).hasSize(2);
		assertThat(payloads.get(0)).isEqualTo(payloads.get(1));
		assertThat(jdbc.sql("select delivery_attempt from outbox where instance_id = :id order by id").param("id", id)
			.query(Integer.class).list()).containsExactly(1, 2);
	}

	@Test
	void closeFreesTheRecordKeyAndTellsTheTeam() {
		String close = "/instances/" + id + "/close";
		acknowledge(DeliveryOutcome.FAILED, 1, "DB_DOWN");
		String key = get(CARL, "/instances/" + id).text("recordKey");
		start(client, startRequest("beneficiary-change", key, Map.of())).refused(ErrorCode.OPEN_INSTANCE_EXISTS);
		post("officer-a:PAYMENTS_CHECKER", close, null).refused(ErrorCode.NOT_ALLOWED_HERE);
		post(ADMIN, close, null).refused(ErrorCode.NOT_FOUND);

		assertThat(post(CARL, close, null).ok().text("status")).isEqualTo("CANCELLED");

		assertThat(jdbc.sql("""
				select (payload ->> 'type') || ' ' || (payload ->> 'status') from outbox
				where instance_id = :id order by id desc limit 1
				""").param("id", id).query(String.class).single()).isEqualTo("ENDED CANCELLED");
		start(client, startRequest("beneficiary-change", key, Map.of())).ok();
		post(CARL, close, null).refused(ErrorCode.INVALID_STATUS);
	}

	private void acknowledge(DeliveryOutcome outcome, int attempt, String errorCode) {
		deliveries.acknowledge(client, new Acknowledgement(id, attempt, outcome, errorCode));
	}

	private void assertStatus(String status, String errorCode) {
		Answer now = get(CARL, "/instances/" + id).ok();
		assertThat(now.text("status")).isEqualTo(status);
		assertThat(now.body().path("errorCode").asString(null)).isEqualTo(errorCode);
	}

	private int auditEntries() {
		return jdbc.sql("select count(*) from audit_log where instance_id = :id").param("id", id).query(Integer.class)
			.single();
	}

	private void sentMinutesAgo(int minutes) {
		assertThat(jdbc.sql("""
				update workflow_instance set delivery_sent_at = now() - make_interval(mins => :minutes)
				where id = :id and delivery_sent_at is not null
				""").param("minutes", minutes).param("id", id).update()).isEqualTo(1);
	}

}
