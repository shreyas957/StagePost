package com.stagepost.server.outbox;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.stagepost.api.event.Topics;
import com.stagepost.server.ServerIT;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.ConsumerFactory;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sending events to a real Kafka.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class OutboxPublisherIT extends ServerIT {

	@Autowired
	private OutboxPublisher publisher;

	@Autowired
	private ConsumerFactory<Object, Object> consumers;

	@Test
	void twoPublishersSendEachEventOnceAndInOrder() throws Exception {
		String client = newClient("loan-application");
		String other = newClient("beneficiary-change");
		List<UUID> loans = new ArrayList<>();
		// More than one batch of 100
		for (int i = 0; i < 110; i++) {
			UUID id = startLoan(client, 620000);
			act("ben:LOAN_OFFICER", id, 1, "accept").ok();
			act("cleo:CREDIT_ANALYST", id, 2, "done", Map.of("riskScore", 1), null).ok();
			act("dana:LOAN_COMMITTEE", id, 4, "decline", Map.of(), "No").ok();
			loans.add(id);
		}
		UUID foreign = startBeneficiary(other);
		act("carl:PAYMENTS_CHECKER", foreign, 1, "approve").ok();

		try (ExecutorService servers = Executors.newFixedThreadPool(2)) {
			List<Future<?>> running = new ArrayList<>();
			for (int i = 0; i < 2; i++) {
				running.add(servers.submit(() -> {
					while (unsent() > 0) {
						publisher.publish();
					}
				}));
			}
			for (Future<?> server : running) {
				server.get();
			}
		}

		Map<String, List<String>> received = new LinkedHashMap<>();
		for (ConsumerRecord<Object, Object> message : read(client, 220)) {
			received.computeIfAbsent((String) message.key(), id -> new ArrayList<>())
				.add(mapper.readTree((String) message.value()).path("type").asString());
		}
		assertThat(received.keySet()).containsExactlyInAnyOrderElementsOf(loans.stream().map(UUID::toString).toList());
		assertThat(received.values()).allMatch(List.of("STATE_ENTERED", "ENDED")::equals);
		assertThat(read(other, 1)).extracting(ConsumerRecord::key).containsExactly(foreign.toString());
	}

	private int unsent() {
		return jdbc.sql("select count(*) from outbox where sent_at is null").query(Integer.class).single();
	}

	/** Reads this many messages, and then a little longer to notice extra ones. */
	private List<ConsumerRecord<Object, Object>> read(String client, int expected) {
		List<ConsumerRecord<Object, Object>> messages = new ArrayList<>();
		try (Consumer<Object, Object> consumer = consumers.createConsumer("test-" + UUID.randomUUID(), "")) {
			consumer.subscribe(List.of(Topics.events(client)));
			long end = System.nanoTime() + Duration.ofSeconds(20).toNanos();
			while (messages.size() < expected && System.nanoTime() < end) {
				consumer.poll(Duration.ofMillis(200)).forEach(messages::add);
			}
			consumer.poll(Duration.ofSeconds(1)).forEach(messages::add);
		}
		return messages;
	}

}
