package com.stagepost.server;

import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import com.stagepost.api.ErrorCode;
import com.stagepost.api.event.Topics;
import com.stagepost.server.security.HeaderLoginConfiguration;
import com.stagepost.team.Beneficiary;
import com.stagepost.team.Loan;
import com.stagepost.team.TeamApplication;
import com.stagepost.team.TeamRecords;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.kafka.core.KafkaTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * The server and a team's application together, connected only by REST and Kafka, each with its own
 * database. Everything runs by itself, as in real use, and some tests break things on purpose.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
		properties = { "stagepost.outbox.publish-interval=200ms", "stagepost.delivery.ack-check-interval=200ms",
				"stagepost.delivery.ack-timeout=8s", "spring.kafka.consumer.properties.metadata.max.age.ms=500" })
@Import({ TestcontainersConfiguration.class, HeaderLoginConfiguration.class })
@ExtendWith(OutputCaptureExtension.class)
class EndToEndIT extends ServerIT {

	private static final String BEN = "ben:LOAN_OFFICER";

	private static final String CLEO = "cleo:CREDIT_ANALYST";

	private static final String MIA = "mia:LOAN_MANAGER";

	private static final Loan SMALL = new Loan(new BigDecimal("1000.50"), "SG", "HOME", null);

	@Autowired
	private PostgreSQLContainer postgres;

	@Autowired
	private KafkaContainer kafka;

	@Autowired
	private KafkaTemplate<String, String> template;

	@LocalServerPort
	private int port;

	@TempDir
	private Path folder;

	private String client;

	private ConfigurableApplicationContext application;

	private TeamRecords team;

	@BeforeEach
	void prepare() {
		client = newClient("loan-application", "beneficiary-change");
		owner().sql("create database \"" + client + "\"").update();
	}

	@AfterEach
	void stop() {
		if (application != null) {
			application.close();
		}
	}

	@Test
	void anApprovedLoanIsARowInTheTeamsDatabase() {
		startTeam();
		UUID id = team.apply("L-1", new Loan(new BigDecimal("620000.10"), "SG", "HOME", null), "officer-a");
		act(BEN, id, 1, "accept").ok();
		act(CLEO, id, 2, "done", Map.of("riskScore", 42), null).ok();
		await().until(() -> team.heard().contains("L-1 committee"));
		act("dana:LOAN_COMMITTEE", id, 4, "approve").ok();
		assertThat(team.savedLoans("L-1")).isZero();
		act("eli:LOAN_COMMITTEE", id, 4, "approve").ok();

		awaitStatus(id, "DELIVERED");
		assertThat(team.savedLoans("L-1")).isEqualTo(1);
		assertThat(teamDatabase("select amount || ' ' || risk_score from loan")).containsExactly("620000.10 42");
	}

	@Test
	void theTeamHearsThatALoanWasDeclined() {
		startTeam();
		UUID id = team.apply("L-1", SMALL, "officer-a");
		act(BEN, id, 1, "decline", Map.of(), "No documents").ok();
		await().until(() -> team.heard().contains("L-1 CLOSED declined"));
		assertThat(team.savedLoans("L-1")).isZero();
	}

	@Test
	void aSaveThatKeepsFailingCanBeRetriedByAPerson() {
		startTeam("--stagepost.save-retries=0");
		team.failNextSaves(1);
		UUID id = approved("L-1");
		awaitStatus(id, "DELIVERY_FAILED");
		assertThat(team.savedLoans("L-1")).isZero();
		post("officer-a:LOAN_OFFICER", "/instances/" + id + "/retry", null).refused(ErrorCode.NOT_ALLOWED_HERE);

		post(BEN, "/instances/" + id + "/retry", null).ok();

		awaitStatus(id, "DELIVERED");
		assertThat(team.savedLoans("L-1")).isEqualTo(1);
	}

	@Test
	void kafkaStopsAtTheLastApproval(CapturedOutput output) {
		startTeam();
		UUID id = team.apply("L-1", SMALL, "officer-a");
		act(BEN, id, 1, "accept").ok();
		act(CLEO, id, 2, "done", Map.of("riskScore", 42), null).ok();
		kafka.getDockerClient().pauseContainerCmd(kafka.getContainerId()).exec();
		try {
			act(MIA, id, 4, "approve").ok();
			await().atMost(Duration.ofSeconds(40)).until(() -> output.getOut().contains("Could not send events to ["));
			// Longer than the time limit for an acknowledgement, which must not run while Kafka is down
			await().during(Duration.ofSeconds(9)).atMost(Duration.ofSeconds(10))
				.until(() -> status(id).equals("DELIVERING"));
			assertThat(jdbc.sql("select delivery_sent_at is null from workflow_instance where id = :id").param("id", id)
				.query(Boolean.class).single()).isTrue();
		}
		finally {
			kafka.getDockerClient().unpauseContainerCmd(kafka.getContainerId()).exec();
		}
		await().atMost(Duration.ofSeconds(60)).until(() -> status(id).equals("DELIVERED"));
		assertThat(team.savedLoans("L-1")).isEqualTo(1);
		assertThat(output).doesNotContain("1000.5");
	}

	@Test
	void theApplicationDiesAfterItsCommit() throws Exception {
		Process process = startTeamInItsOwnProcess();
		UUID id = start(client, startRequest("loan-application", "L-1",
				Map.of("amount", 1000, "country", "SG", "product", "HOME"))).ok().instanceId();
		approve(id);
		assertThat(process.waitFor(60, TimeUnit.SECONDS)).isTrue();
		assertThat(process.exitValue()).isEqualTo(1);
		assertThat(teamDatabase("select reference from loan")).containsExactly("L-1");
		assertThat(status(id)).isNotEqualTo("DELIVERED");

		startTeam();

		await().atMost(Duration.ofSeconds(60)).until(() -> status(id).equals("DELIVERED"));
		assertThat(team.savedLoans("L-1")).isEqualTo(1);
	}

	@Test
	void theSameDeliverySentTenTimes() {
		startTeam();
		UUID id = approved("L-1");
		awaitStatus(id, "DELIVERED");
		String payload = jdbc.sql("""
				select payload::text from outbox where instance_id = :id and delivery_attempt = 1
				""").param("id", id).query(String.class).single();
		for (int i = 0; i < 10; i++) {
			template.send(Topics.events(client), id.toString(), payload);
		}
		// Same key and so the same order: when the last one is handled, so are the ten
		template.send(Topics.events(client), id.toString(), """
				{"eventId": "%s", "type": "STATE_ENTERED", "instanceId": "%s", "workflow": "loan-application",
				 "state": "marker", "visit": 1, "recordKey": "L-1"}
				""".formatted(UUID.randomUUID(), id));
		await().atMost(Duration.ofSeconds(30)).until(() -> team.heard().contains("L-1 marker"));
		assertThat(team.savedLoans("L-1")).isEqualTo(1);
		assertThat(status(id)).isEqualTo("DELIVERED");
	}

	@Test
	void theApplicationIsDownForLongerThanTheLimit() {
		UUID id = start(client, startRequest("loan-application", "L-1",
				Map.of("amount", 1000, "country", "SG", "product", "HOME"))).ok().instanceId();
		approve(id);
		await().atMost(Duration.ofSeconds(30)).until(() -> status(id).equals("DELIVERY_FAILED"));
		assertThat(get(BEN, "/instances/" + id).text("errorCode")).isEqualTo("NO_ACK");

		startTeam();

		await().atMost(Duration.ofSeconds(60)).until(() -> status(id).equals("DELIVERED"));
		assertThat(team.savedLoans("L-1")).isEqualTo(1);
	}

	@Test
	void aBeneficiaryIsChanged() {
		startTeam();
		team.overwrite("B-1", new Beneficiary("Ann", "DE01"));
		UUID id = team.change("B-1", new Beneficiary("Ann", "DE02"), "clerk");
		assertThat(get("clerk", "/instances/" + id).body().path("previousData").path("iban").asString()).isEqualTo("DE01");
		act("clerk:PAYMENTS_CHECKER", id, 1, "approve").refused(ErrorCode.NOT_ALLOWED_HERE);
		act("carl:PAYMENTS_CHECKER", id, 1, "approve").ok();
		awaitStatus(id, "DELIVERED");
		assertThat(team.beneficiary("B-1")).isEqualTo(new Beneficiary("Ann", "DE02"));
	}

	@Test
	void aBeneficiaryThatChangedMeanwhileIsNotOverwritten() {
		startTeam();
		team.overwrite("B-1", new Beneficiary("Ann", "DE01"));
		UUID id = team.change("B-1", new Beneficiary("Ann", "DE02"), "clerk");
		team.overwrite("B-1", new Beneficiary("Ann", "DE99"));

		act("carl:PAYMENTS_CHECKER", id, 1, "approve").ok();

		awaitStatus(id, "CONFLICT");
		assertThat(team.beneficiary("B-1")).isEqualTo(new Beneficiary("Ann", "DE99"));
		post("carl:PAYMENTS_CHECKER", "/instances/" + id + "/retry", null).refused(ErrorCode.INVALID_STATUS);
	}

	@Test
	void aWorkflowThatIsOnlyAFileRunsWithoutARestart() {
		String key = "third-" + client;
		publish(client, "purchase-request", workflowFile("purchase-request"));
		UUID id = start(client, startRequest("purchase-request", key, Map.of("amount", 1000, "supplier", "ACME"))).ok()
			.instanceId();
		act("rita:REVIEWER", id, 1, "forward", Map.of("budget", "B-1"), null).ok();
		assertThat(act("mia:MANAGER", id, 3, "approve").ok().text("state")).isEqualTo("ordered");
	}

	private UUID approved(String reference) {
		UUID id = team.apply(reference, SMALL, "officer-a");
		approve(id);
		return id;
	}

	private void approve(UUID id) {
		act(BEN, id, 1, "accept").ok();
		act(CLEO, id, 2, "done", Map.of("riskScore", 42), null).ok();
		act(MIA, id, 4, "approve").ok();
	}

	private String status(UUID id) {
		return jdbc.sql("select status from workflow_instance where id = :id").param("id", id).query(String.class)
			.single();
	}

	private void awaitStatus(UUID id, String status) {
		await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(status(id)).isEqualTo(status));
	}

	private void startTeam(String... more) {
		List<String> settings = new ArrayList<>(settings());
		settings.addAll(List.of(more));
		application = TeamApplication.start(settings.toArray(String[]::new));
		team = application.getBean(TeamRecords.class);
	}

	private Process startTeamInItsOwnProcess() throws Exception {
		List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
				"-cp", System.getProperty("java.class.path"), TeamApplication.class.getName()));
		command.addAll(settings());
		command.add("--team.die-after-commit=true");
		File log = folder.resolve("team.log").toFile();
		return new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log).start();
	}

	private List<String> settings() {
		return List.of("--spring.datasource.url=" + teamAddress(), "--spring.datasource.username=" + postgres.getUsername(),
				"--spring.datasource.password=" + postgres.getPassword(),
				"--spring.kafka.bootstrap-servers=" + kafka.getBootstrapServers(),
				"--stagepost.url=http://localhost:" + port, "--stagepost.client-key=" + client,
				"--team.oauth-client-id=" + client);
	}

	private String teamAddress() {
		return "jdbc:postgresql://" + postgres.getHost() + ":" + postgres.getFirstMappedPort() + "/" + client;
	}

	private List<String> teamDatabase(String sql) {
		return JdbcClient
			.create(new DriverManagerDataSource(teamAddress(), postgres.getUsername(),
					postgres.getPassword()))
			.sql(sql)
			.query(String.class)
			.list();
	}

}
