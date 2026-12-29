package com.stagepost.server.outbox;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.stagepost.api.event.Topics;
import com.stagepost.core.client.ClientService;
import com.stagepost.core.client.ClientServiceRepository;
import org.apache.kafka.clients.admin.NewTopic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Creates the two topics of each calling service. Does nothing for topics that exist.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component
public class TopicCreator {

	private static final Logger log = LoggerFactory.getLogger(TopicCreator.class);

	private final Set<Long> done = ConcurrentHashMap.newKeySet();

	private final KafkaAdmin admin;

	private final ClientServiceRepository clients;

	private final OutboxSettings settings;

	TopicCreator(KafkaAdmin admin, ClientServiceRepository clients, OutboxSettings settings) {
		this.admin = admin;
		this.clients = clients;
		this.settings = settings;
	}

	/** At startup, and later for clients whose topics could not be created because Kafka was down. */
	@Scheduled(fixedDelayString = "PT1M")
	void createMissing() {
		for (ClientService client : clients.findAll()) {
			if (!done.contains(client.id()) && !create(client)) {
				return;
			}
		}
	}

	/** Returns false if Kafka did not answer. */
	public boolean create(ClientService client) {
		try {
			admin.createOrModifyTopics(topic(Topics.events(client.clientKey())), topic(Topics.acks(client.clientKey())));
			done.add(client.id());
			return true;
		}
		catch (KafkaException ex) {
			log.warn("Could not create the topics of {}; trying again in a minute", client.clientKey());
			return false;
		}
	}

	private NewTopic topic(String name) {
		return new NewTopic(name, Optional.of(settings.topicPartitions()), Optional.empty());
	}

}
