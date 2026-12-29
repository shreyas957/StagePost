package com.stagepost.server.web;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.stagepost.api.ErrorCode;
import com.stagepost.api.event.Topics;
import com.stagepost.core.client.ClientServiceRepository;
import com.stagepost.server.ServerIT;
import com.stagepost.server.outbox.TopicCreator;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaAdmin;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Registering calling services.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class ClientControllerIT extends ServerIT {

	private static final Map<String, Object> REFUNDS = Map.of("clientKey", "refunds", "oauthClientId",
			"refund-service", "ownerRole", "REFUND_OWNER");

	@Autowired
	private KafkaAdmin kafka;

	@Autowired
	private TopicCreator topics;

	@Autowired
	private ClientServiceRepository clients;

	@Test
	void registersOnceAndCreatesBothTopics() {
		Answer answer = post(ADMIN, "/clients", REFUNDS);
		assertThat(answer.status()).isEqualTo(201);
		assertThat(answer.text("ownerRole")).isEqualTo("REFUND_OWNER");
		assertThat(kafka.describeTopics(Topics.events("refunds"), Topics.acks("refunds")))
			.hasSize(2)
			.allSatisfy((name, topic) -> assertThat(topic.partitions()).hasSize(3));

		post(ADMIN, "/clients", REFUNDS).refused(ErrorCode.INVALID_DATA);
		post(ADMIN, "/clients", with("clientKey", "refunds2")).refused(ErrorCode.INVALID_DATA);
		assertThat(topics.create(clients.findByClientKey("refunds").orElseThrow())).isTrue();
	}

	@Test
	void onlyAdminsRegister() {
		for (String caller : List.of("olga:OWNER", "@refunds", "nobody")) {
			assertThat(post(caller, "/clients", REFUNDS).refused(ErrorCode.NOT_PERMITTED).status()).isEqualTo(403);
		}
	}

	@ParameterizedTest
	@CsvSource({ "clientKey, Refunds", "clientKey, r", "clientKey, a.b", "oauthClientId, ' '", "ownerRole, ''",
			"pageUrlHost, https://example.com", "pageUrlHost, user@example.com" })
	void refusesValuesThatCannotWork(String field, String value) {
		post(ADMIN, "/clients", with(field, value)).refused(ErrorCode.INVALID_DATA);
	}

	private static Map<String, Object> with(String field, String value) {
		Map<String, Object> request = new HashMap<>(REFUNDS);
		request.put(field, value);
		return request;
	}

	/** More partitions would send later events of a running instance to another partition, out of order. */
	@Test
	void anExistingTopicKeepsItsPartitions() throws Exception {
		String key = "kept-" + UUID.randomUUID().toString().substring(0, 8);
		String topic = "workflow.events." + key;
		try (AdminClient direct = AdminClient
			.create(kafka.getConfigurationProperties())) {
			direct.createTopics(List.of(new NewTopic(topic, 1, (short) 1)))
				.all()
				.get();
			post(ADMIN, "/clients", Map.of("clientKey", key, "oauthClientId", key, "ownerRole", "OWNER")).ok();
			assertThat(direct.describeTopics(List.of(topic)).allTopicNames().get().get(topic).partitions())
				.hasSize(1);
		}
	}

}
