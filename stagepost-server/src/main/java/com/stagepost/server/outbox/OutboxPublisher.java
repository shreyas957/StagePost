package com.stagepost.server.outbox;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.stagepost.core.instance.InstanceRepository;
import com.stagepost.core.outbox.OutboxEvent;
import com.stagepost.core.outbox.OutboxRepository;
import org.apache.kafka.common.errors.RecordTooLargeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sends the events in the outbox to Kafka, in order for each instance. Only one server sends at a time.
 * If it stops between sending and marking, the same event is sent again, which the SDK ignores.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component
public class OutboxPublisher {

	private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

	private static final int BATCH = 100;

	/** Longer than Kafka's own limit for one message, delivery.timeout.ms. */
	private static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(15);

	/** When Kafka is down, each topic costs a wait. After this long the rest is left for the next batch. */
	private static final Duration LONGEST_BATCH = Duration.ofSeconds(20);

	private final OutboxRepository outbox;

	private final InstanceRepository instances;

	private final KafkaTemplate<String, String> kafka;

	private final TransactionTemplate transaction;

	OutboxPublisher(OutboxRepository outbox, InstanceRepository instances, KafkaTemplate<String, String> kafka,
			TransactionTemplate transaction) {
		this.outbox = outbox;
		this.instances = instances;
		this.kafka = kafka;
		this.transaction = transaction;
	}

	@Scheduled(fixedDelayString = "${stagepost.outbox.publish-interval:1s}")
	public void publish() {
		Set<String> failedTopics = new HashSet<>();
		while (Boolean.TRUE.equals(transaction.execute(status -> publishBatch(failedTopics)))) {
			// a full batch means that there may be more
		}
		if (!failedTopics.isEmpty()) {
			log.warn("Could not send events to {}; trying again", failedTopics);
		}
	}

	/** Returns whether there may be more to send. */
	private boolean publishBatch(Set<String> failedTopics) {
		if (!outbox.tryLock()) {
			return false;
		}
		Instant start = Instant.now();
		int failedBefore = failedTopics.size();
		List<OutboxEvent> events = outbox.findNext(failedTopics, BATCH);
		Map<OutboxEvent, Future<?>> sending = new LinkedHashMap<>();
		boolean tookTooLong = false;
		for (OutboxEvent event : events) {
			tookTooLong = Duration.between(start, Instant.now()).compareTo(LONGEST_BATCH) > 0;
			if (tookTooLong) {
				break;
			}
			if (!failedTopics.contains(event.topic())) {
				try {
					sending.put(event, kafka.send(event.topic(), event.instanceId().toString(), event.payload()));
				}
				catch (KafkaException ex) {
					if (ex.getCause() instanceof RecordTooLargeException) {
						// Trying again cannot help, and the other events of this topic must not wait for it
						log.error("Event {} of instance {} is larger than Kafka allows and cannot be sent", event.eventId(),
								event.instanceId());
					}
					else {
						failedTopics.add(event.topic());
					}
				}
			}
		}
		sending.forEach((event, answer) -> {
			if (arrived(answer)) {
				Instant now = Instant.now();
				outbox.markSent(event.id(), now);
				if (event.deliveryAttempt() != null) {
					instances.markDeliverySent(event.instanceId(), event.deliveryAttempt(), now);
				}
			}
			else {
				failedTopics.add(event.topic());
			}
		});
		// After a batch that was cut short, the next one skips the topics that took so long
		boolean mayBeMore = events.size() == BATCH || tookTooLong;
		return mayBeMore && (!sending.isEmpty() || failedTopics.size() > failedBefore);
	}

	private static boolean arrived(Future<?> answer) {
		try {
			answer.get(ANSWER_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
			return true;
		}
		catch (ExecutionException | TimeoutException ex) {
			return false;
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			return false;
		}
	}

}
