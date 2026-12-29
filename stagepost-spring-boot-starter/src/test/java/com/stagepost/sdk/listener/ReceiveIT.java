package com.stagepost.sdk.listener;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.stagepost.api.event.Acknowledgement;
import com.stagepost.api.event.DeliverEvent;
import com.stagepost.api.event.DeliveryOutcome;
import com.stagepost.api.event.StateEnteredEvent;
import com.stagepost.sdk.Databases;
import com.stagepost.sdk.receive.DeliveredRecord;
import com.stagepost.sdk.receive.EndedEvent;
import com.stagepost.sdk.receive.OnDelivered;
import com.stagepost.sdk.receive.OnEnded;
import com.stagepost.sdk.receive.OnState;
import com.stagepost.sdk.receive.StateEvent;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A whole application with the SDK, a real Kafka and a real PostgreSQL database. The test plays the
 * StagePost server.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Testcontainers(parallel = true)
class ReceiveIT {

	private static final String EVENTS = "workflow.events.lending";

	private static final String ACKS = "workflow.acks.lending";

	private static final JsonMapper json = JsonMapper.builder().build();

	@Container
	static final PostgreSQLContainer postgres = Databases.postgres();

	@Container
	static final KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("apache/kafka-native:4.4.0"));

	private static ConfigurableApplicationContext app;

	private static KafkaTemplate<String, String> server;

	private static KafkaConsumer<String, String> acks;

	private static final List<ConsumerRecord<String, String>> received = new ArrayList<>();

	@BeforeAll
	@SuppressWarnings("unchecked")
	static void start() throws Exception {
		Databases.createTables(Databases.connect(postgres));
		app = startApp();
		// created after the application, to see that it finds them
		try (Admin admin = Admin.create(Map.of("bootstrap.servers", kafka.getBootstrapServers()))) {
			admin.createTopics(List.of(new NewTopic(EVENTS, 1, (short) 1), new NewTopic(ACKS, 1, (short) 1)))
				.all()
				.get(30, TimeUnit.SECONDS);
		}
		server = app.getBean(KafkaTemplate.class);
		acks = new KafkaConsumer<>(Map.of("bootstrap.servers", kafka.getBootstrapServers(), "group.id", "server",
				"auto.offset.reset", "earliest"), new StringDeserializer(), new StringDeserializer());
		acks.subscribe(List.of(ACKS));
	}

	@AfterAll
	static void stop() {
		acks.close();
		app.close();
	}

	private static ConfigurableApplicationContext startApp() {
		return new SpringApplicationBuilder(LendingApp.class).web(WebApplicationType.NONE)
			.properties(settings())
			.run();
	}

	private static Map<String, Object> settings() {
		Map<String, Object> settings = new HashMap<>();
		settings.put("stagepost.url", "http://localhost:1");
		settings.put("stagepost.client-key", "lending");
		settings.put("stagepost.save-retries", "1");
		settings.put("spring.datasource.url", postgres.getJdbcUrl());
		settings.put("spring.datasource.username", postgres.getUsername());
		settings.put("spring.datasource.password", postgres.getPassword());
		settings.put("spring.kafka.bootstrap-servers", kafka.getBootstrapServers());
		// the application's own Kafka settings must not disturb the SDK
		settings.put("spring.kafka.consumer.value-deserializer",
				"org.apache.kafka.common.serialization.LongDeserializer");
		settings.put("spring.kafka.consumer.group-id", "lending-app");
		settings.put("spring.kafka.consumer.properties.max.poll.interval.ms", "900");
		settings.put("spring.kafka.producer.retries", "0");
		settings.put("spring.kafka.producer.properties.enable.idempotence", "false");
		settings.put("spring.kafka.producer.properties.max.in.flight.requests.per.connection", "10");
		return settings;
	}

	@Test
	void savesAcknowledgesAndIgnoresRepeats() {
		DeliverEvent event = deliver("loan");
		for (int i = 0; i < 10; i++) {
			send(event.instanceId(), json.writeValueAsString(event));
		}
		List<Acknowledgement> results = acksFor(event.instanceId(), 10);
		assertThat(results).containsOnly(new Acknowledgement(event.instanceId(), 1, DeliveryOutcome.SAVED, null));
		assertThat(rows(event)).isEqualTo(1);
	}

	@Test
	void triesAFailedSaveAgain() {
		DeliverEvent event = deliver("fails-once");
		send(event.instanceId(), json.writeValueAsString(event));
		assertThat(acksFor(event.instanceId(), 1)).extracting(Acknowledgement::outcome)
			.containsExactly(DeliveryOutcome.SAVED);
		assertThat(rows(event)).isEqualTo(1);
	}

	@Test
	void anUnreadableEventDoesNotBlockTheNextOne() {
		send(UUID.randomUUID(), "this is not JSON");
		send(UUID.randomUUID(), "{\"type\":\"FROM_THE_FUTURE\"}");
		send(UUID.randomUUID(), "{\"type\":\"DELIVER\"}");
		server.send(EVENTS, null);
		DeliverEvent event = deliver("loan");
		send(event.instanceId(), json.writeValueAsString(event));
		assertThat(acksFor(event.instanceId(), 1)).hasSize(1);
	}

	@Test
	void aDeliveryWaitsUntilTheDatabaseWorksAgain() throws InterruptedException {
		JdbcClient jdbc = app.getBean(JdbcClient.class);
		jdbc.sql("alter table workflow_inbox rename to gone").update();
		DeliverEvent event = deliver("loan");
		send(event.instanceId(), json.writeValueAsString(event));
		Thread.sleep(4000);
		assertThat(rows(event)).isZero();
		jdbc.sql("alter table gone rename to workflow_inbox").update();
		assertThat(acksFor(event.instanceId(), 1)).extracting(Acknowledgement::outcome)
			.containsExactly(DeliveryOutcome.SAVED);
		assertThat(rows(event)).isEqualTo(1);
	}

	@Test
	void readsOnAfterAStopAndAStart() {
		app.stop();
		DeliverEvent event = deliver("loan");
		app.start();
		send(event.instanceId(), json.writeValueAsString(event));
		assertThat(acksFor(event.instanceId(), 1)).hasSize(1);
	}

	@Test
	void tellsAboutStatesAndEndings() throws InterruptedException {
		UUID instance = UUID.randomUUID();
		send(instance, json.writeValueAsString(
				new StateEnteredEvent(UUID.randomUUID(), instance, "loan", "committee", 4, "LOAN-9")));
		send(instance, json.writeValueAsString(new com.stagepost.api.event.EndedEvent(UUID.randomUUID(), instance,
				"loan", "CANCELLED", null, "LOAN-9")));
		BlockingQueue<Object> heard = app.getBean(LendingApp.class).heard;
		assertThat(heard.poll(60, TimeUnit.SECONDS)).isEqualTo(new StateEvent(instance, "loan", "committee", 4, "LOAN-9"));
		assertThat(heard.poll(60, TimeUnit.SECONDS)).isEqualTo(new EndedEvent(instance, "loan", "CANCELLED", null, "LOAN-9"));
	}

	@Test
	void aNotificationThatKeepsFailingDoesNotBlockTheNextEvent() {
		UUID instance = UUID.randomUUID();
		send(instance, json.writeValueAsString(
				new StateEnteredEvent(UUID.randomUUID(), instance, "always-fails", "committee", 4, "LOAN-9")));
		DeliverEvent event = deliver("loan");
		send(event.instanceId(), json.writeValueAsString(event));
		assertThat(acksFor(event.instanceId(), 1)).hasSize(1);
	}

	private static DeliverEvent deliver(String workflow) {
		return new DeliverEvent(UUID.randomUUID(), UUID.randomUUID(), 1, workflow, "approved",
				"LOAN-" + UUID.randomUUID(), null, Map.of("amount", new BigDecimal("620000.50"), "country", "SG"));
	}

	private static void send(UUID instance, String event) {
		server.send(EVENTS, instance.toString(), event).join();
	}

	private static synchronized List<Acknowledgement> acksFor(UUID instance, int expected) {
		long end = System.nanoTime() + Duration.ofSeconds(90).toNanos();
		while (System.nanoTime() < end) {
			List<Acknowledgement> found = received.stream()
				.filter(ack -> ack.key().equals(instance.toString()))
				.map(ack -> json.readValue(ack.value(), Acknowledgement.class))
				.toList();
			if (found.size() >= expected) {
				return found;
			}
			acks.poll(Duration.ofMillis(200)).forEach(received::add);
		}
		throw new AssertionError("No acknowledgement in time");
	}

	private static int rows(DeliverEvent event) {
		return app.getBean(JdbcClient.class)
			.sql("select count(*) from loan where reference = ?")
			.param(event.recordKey())
			.query(Integer.class)
			.single();
	}

	record Loan(BigDecimal amount, String country) {
	}

	@Configuration(proxyBeanMethods = false)
	@EnableAutoConfiguration
	static class LendingApp {

		final BlockingQueue<Object> heard = new LinkedBlockingQueue<>();

		private final Map<UUID, Boolean> failed = new ConcurrentHashMap<>();

		private final JdbcClient jdbc;

		LendingApp(JdbcClient jdbc) {
			this.jdbc = jdbc;
		}

		@OnDelivered("loan")
		public void save(DeliveredRecord<Loan> result) {
			this.jdbc.sql("insert into loan (reference, amount) values (?, ?)")
				.param(result.recordKey())
				.param(result.data().amount())
				.update();
		}

		@OnDelivered("fails-once")
		public void failsOnce(DeliveredRecord<Loan> result) {
			save(result);
			if (this.failed.putIfAbsent(result.instanceId(), true) == null) {
				throw new IllegalStateException("first try");
			}
		}

		@OnState("loan")
		public void onState(StateEvent event) {
			this.heard.add(event);
		}

		@OnState("always-fails")
		public void alwaysFails(StateEvent event) {
			throw new IllegalStateException("on purpose");
		}

		@OnEnded("loan")
		public void onEnded(EndedEvent event) {
			this.heard.add(event);
		}

	}

}
