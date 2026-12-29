package com.stagepost.server;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import com.stagepost.api.ErrorCode;
import com.stagepost.server.security.HeaderLoginConfiguration;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The whole server with real PostgreSQL and Kafka, and the login by headers. The jobs run only when a
 * test calls them. Callers are written as {@code name:ROLE,ROLE}, and applications as {@code @client}.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@SpringBootTest(properties = { "stagepost.outbox.publish-interval=1h",
		"stagepost.delivery.ack-check-interval=1h",
		"spring.kafka.consumer.properties.metadata.max.age.ms=500" })
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, HeaderLoginConfiguration.class })
public abstract class ServerIT {

	protected static final String ADMIN = "ada:STAGEPOST_ADMIN";

	protected static final String OWNER = "olga:OWNER";

	private static final AtomicInteger clientNumber = new AtomicInteger();

	@Autowired
	protected MockMvcTester mvc;

	@Autowired
	protected JsonMapper mapper;

	/** With the application's own rights. */
	@Autowired
	protected JdbcClient jdbc;

	@Autowired
	private PostgreSQLContainer postgres;

	/** An answer of the REST API. */
	public record Answer(int status, JsonNode body) {

		public Answer ok() {
			assertThat(status).as("%s", body).isBetween(200, 299);
			return this;
		}

		public Answer refused(ErrorCode code) {
			assertThat(body.path("code").asString()).as("%s", body).isEqualTo(code.name());
			return this;
		}

		public String text(String field) {
			return body.path(field).asString();
		}

		public UUID instanceId() {
			return UUID.fromString(text("instanceId"));
		}

	}

	/** With the rights of the tables' owner, which the application does not have. */
	protected JdbcClient owner() {
		return JdbcClient.create(new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(),
				postgres.getPassword()));
	}

	protected static String workflowFile(String name) {
		try (InputStream file = ServerIT.class.getResourceAsStream("/workflows/" + name + ".yaml")) {
			return new String(file.readAllBytes(), StandardCharsets.UTF_8);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	/** Registers a client with a new key and publishes these example files for it. */
	protected String newClient(String... workflows) {
		String key = "client-" + clientNumber.incrementAndGet();
		post(ADMIN, "/clients", Map.of("clientKey", key, "oauthClientId", key, "ownerRole", "OWNER", "pageUrlHost",
				"team.example.com")).ok();
		for (String workflow : workflows) {
			publish(key, workflow, workflowFile(workflow));
		}
		return key;
	}

	/** Uploads and publishes a file. Returns its version. */
	protected int publish(String client, String workflow, String yaml) {
		int version = upload(OWNER, client, workflow, yaml).ok().body().path("version").asInt();
		post(ADMIN, "/clients/" + client + "/workflows/" + workflow + "/versions/" + version + "/publish", null).ok();
		return version;
	}

	protected Answer upload(String who, String client, String workflow, String yaml) {
		return send(HttpMethod.POST, who, "/clients/" + client + "/workflows/" + workflow + "/drafts",
				MediaType.parseMediaType("application/yaml"), yaml, Map.of());
	}

	protected static Map<String, Object> startRequest(String workflow, String recordKey, Map<String, Object> data) {
		return new HashMap<>(
				Map.of("workflow", workflow, "recordKey", recordKey, "starterId", "officer-a", "data", data));
	}

	protected Answer start(String client, Map<String, Object> request) {
		return start(client, UUID.randomUUID().toString(), request);
	}

	protected Answer start(String client, String idempotencyKey, Map<String, Object> request) {
		return send(HttpMethod.POST, "@" + client, "/instances", MediaType.APPLICATION_JSON,
				mapper.writeValueAsString(request), Map.of("Idempotency-Key", idempotencyKey));
	}

	protected UUID startLoan(String client, Object amount) {
		return start(client, startRequest("loan-application", "LOAN-" + UUID.randomUUID(),
				Map.of("amount", amount, "country", "SG", "product", "HOME"))).ok().instanceId();
	}

	protected UUID startBeneficiary(String client) {
		return start(client, startRequest("beneficiary-change", "B-" + UUID.randomUUID(), Map.of("iban", "DE00"))).ok()
			.instanceId();
	}

	protected Answer act(String who, UUID id, int visit, String action) {
		return act(who, id, visit, action, Map.of(), null);
	}

	protected Answer act(String who, UUID id, int visit, String action, Map<String, Object> changes,
			String comment) {
		Map<String, Object> request = new HashMap<>(Map.of("visit", visit, "action", action, "changes", changes));
		request.put("comment", comment);
		return post(who, "/instances/" + id + "/actions", request);
	}

	protected Answer get(String who, String path) {
		return send(HttpMethod.GET, who, path, null, null, Map.of());
	}

	protected Answer post(String who, String path, Object body) {
		return send(HttpMethod.POST, who, path, MediaType.APPLICATION_JSON,
				(body != null) ? mapper.writeValueAsString(body) : null, Map.of());
	}

	protected Answer send(HttpMethod method, String who, String path, MediaType type, String body,
			Map<String, String> headers) {
		MockMvcTester.MockMvcRequestBuilder request = mvc.method(method).uri("/api/v1" + path);
		if (who.startsWith("@")) {
			request.header("X-Dev-Client", who.substring(1));
		}
		else {
			String[] parts = who.split(":", 2);
			request.header("X-Dev-User", parts[0]).header("X-Dev-Roles", (parts.length > 1) ? parts[1] : "");
		}
		headers.forEach(request::header);
		if (body != null) {
			request.contentType(type).content(body);
		}
		MvcTestResult result = request.exchange();
		try {
			String text = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
			return new Answer(result.getResponse().getStatus(), text.isEmpty() ? mapper.nullNode() : mapper.readTree(text));
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	protected static List<String> texts(JsonNode list, String field) {
		return list.valueStream().map(entry -> entry.path(field).asString()).toList();
	}

}
