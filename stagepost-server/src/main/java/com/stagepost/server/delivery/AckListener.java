package com.stagepost.server.delivery;

import com.stagepost.api.event.Acknowledgement;
import com.stagepost.api.event.Topics;
import com.stagepost.server.json.Json;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Reads the acknowledgements of all calling services.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component
class AckListener {

	private static final Logger log = LoggerFactory.getLogger(AckListener.class);

	private final DeliveryService deliveries;

	private final Json json;

	AckListener(DeliveryService deliveries, Json json) {
		this.deliveries = deliveries;
		this.json = json;
	}

	@KafkaListener(topicPattern = "workflow\\.acks\\..+")
	void receive(ConsumerRecord<String, String> message) {
		Acknowledgement acknowledgement = read(message);
		if (acknowledgement == null) {
			// Without the content, because it could be anything
			log.warn("Skipped an unreadable acknowledgement at {}-{}, offset {}", message.topic(), message.partition(),
					message.offset());
			return;
		}
		deliveries.acknowledge(message.topic().substring(Topics.ACKS_PREFIX.length()), acknowledgement);
	}

	private Acknowledgement read(ConsumerRecord<String, String> message) {
		if (message.value() == null) {
			return null;
		}
		try {
			Acknowledgement read = json.read(message.value(), Acknowledgement.class);
			return (read != null && read.instanceId() != null && read.outcome() != null) ? read : null;
		}
		catch (JacksonException ex) {
			return null;
		}
	}

}
