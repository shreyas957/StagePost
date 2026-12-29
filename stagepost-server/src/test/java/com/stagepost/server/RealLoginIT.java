package com.stagepost.server;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import com.stagepost.server.security.KeycloakContainers;
import com.stagepost.team.Loan;
import com.stagepost.team.TeamApplication;
import com.stagepost.team.TeamRecords;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * The whole way with real tokens from Keycloak: a team's application signs in by itself, starts a loan
 * for the person who is signed in there, people approve it, and it arrives in the team's database.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Testcontainers
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
		"stagepost.outbox.publish-interval=200ms", "spring.kafka.consumer.properties.metadata.max.age.ms=500" })
@Import(TestcontainersConfiguration.class)
class RealLoginIT {

	private static final int KEYCLOAK_PORT = KeycloakContainers.freePort();

	private static final String REALM = "http://localhost:" + KEYCLOAK_PORT + "/realms/stagepost";

	private static final String TOKENS = REALM + "/protocol/openid-connect/token";

	/** The fixed ID of officer1 in the realm file. */
	private static final String OFFICER_1 = "00000000-0000-4000-8000-000000000001";

	@Container
	static final GenericContainer<?> keycloak = KeycloakContainers.create(KEYCLOAK_PORT, 8080);

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private PostgreSQLContainer postgres;

	@Autowired
	private KafkaContainer kafka;

	@LocalServerPort
	private int port;

	@DynamicPropertySource
	static void addresses(DynamicPropertyRegistry registry) {
		registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> REALM);
		registry.add("spring.security.oauth2.client.provider.stagepost.issuer-uri", () -> REALM);
	}

	@Test
	void fromTheTeamsApplicationAndBack() throws Exception {
		send("admin", "/clients", MediaType.APPLICATION_JSON,
				Map.of("clientKey", "lending", "oauthClientId", "lending-service", "ownerRole", "LENDING_OWNER"));
		String workflow = "/clients/lending/workflows/loan-application";
		send("lending-owner", workflow + "/drafts", MediaType.parseMediaType("application/yaml"),
				new ClassPathResource("workflows/loan-application.yaml").getContentAsByteArray());
		send("admin", workflow + "/versions/1/publish", MediaType.APPLICATION_JSON, Map.of());

		try (ConfigurableApplicationContext application = startTeam()) {
			TeamRecords team = application.getBean(TeamRecords.class);
			UUID id = signedIn("officer1",
					() -> team.apply("L-1", new Loan(new BigDecimal("1000.50"), "SG", "HOME", null)));
			assertThat(jdbc.sql("select starter_id from workflow_instance").query(String.class).single())
				.isEqualTo(OFFICER_1);

			act("officer2", id, 1, "accept", Map.of());
			act("analyst", id, 2, "done", Map.of("riskScore", 42));
			act("manager", id, 4, "approve", Map.of());

			await().atMost(Duration.ofSeconds(40)).until(() -> team.savedLoans("L-1") == 1);
			await().atMost(Duration.ofSeconds(10))
				.until(() -> jdbc.sql("select status from workflow_instance").query(String.class).single()
					.equals("DELIVERED"));
		}
	}

	private ConfigurableApplicationContext startTeam() {
		JdbcClient
			.create(new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()))
			.sql("create database lending")
			.update();
		String client = "--spring.security.oauth2.client.registration.stagepost.";
		return TeamApplication.start(
				"--spring.datasource.url=jdbc:postgresql://" + postgres.getHost() + ":" + postgres.getFirstMappedPort()
						+ "/lending",
				"--spring.datasource.username=" + postgres.getUsername(),
				"--spring.datasource.password=" + postgres.getPassword(),
				"--spring.kafka.bootstrap-servers=" + kafka.getBootstrapServers(), "--stagepost.url=http://localhost:" + port,
				"--stagepost.client-key=lending", client + "client-id=lending-service",
				client + "client-secret=lending-service-dev-secret",
				client + "authorization-grant-type=client_credentials",
				"--spring.security.oauth2.client.provider.stagepost.token-uri=" + TOKENS);
	}

	/** As if this person had called the team's own API. */
	private static UUID signedIn(String username, Supplier<UUID> work) {
		JwtDecoder decoder = JwtDecoders.fromIssuerLocation(REALM);
		SecurityContextHolder.getContext()
			.setAuthentication(new JwtAuthenticationToken(decoder.decode(token(username)), List.of()));
		try {
			return work.get();
		}
		finally {
			SecurityContextHolder.clearContext();
		}
	}

	private void act(String username, UUID id, int visit, String action, Map<String, Object> changes) {
		send(username, "/instances/" + id + "/actions", MediaType.APPLICATION_JSON,
				Map.of("visit", visit, "action", action, "changes", changes));
	}

	/** Any refusal becomes an exception. */
	private void send(String username, String path, MediaType type, Object body) {
		RestClient.create("http://localhost:" + port + "/api/v1")
			.post()
			.uri(path)
			.headers(headers -> headers.setBearerAuth(token(username)))
			.contentType(type)
			.body(body)
			.retrieve()
			.toBodilessEntity();
	}

	private static String token(String username) {
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		Map.of("grant_type", "password", "client_id", "stagepost-dev", "username", username, "password", "secret")
			.forEach(form::add);
		return RestClient.create()
			.post()
			.uri(TOKENS)
			.contentType(MediaType.APPLICATION_FORM_URLENCODED)
			.body(form)
			.retrieve()
			.body(JsonNode.class)
			.path("access_token")
			.asString();
	}

}
