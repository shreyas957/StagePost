package com.stagepost.server.security;

import java.util.Map;
import java.util.UUID;

import com.stagepost.api.ErrorCode;
import com.stagepost.server.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The rules of a workflow on the whole server, with signed tokens and no test login. The provider gives
 * a person another {@code sub} in every application, which is where comparing the starter can go wrong.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@SpringBootTest(properties = "stagepost.outbox.publish-interval=1h")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SignedTokenRulesIT {

	private static final TestLoginProvider provider = new TestLoginProvider(TokenLayout.NAMESPACED_CLAIM)
		.person("admin", "STAGEPOST_ADMIN")
		.person("lending-owner", "LENDING_OWNER")
		.person("officer1", "LOAN_OFFICER")
		.person("officer2", "LOAN_OFFICER")
		.person("analyst", "CREDIT_ANALYST", "LOAN_COMMITTEE")
		.person("manager", "LOAN_MANAGER")
		.person("committee1", "LOAN_COMMITTEE")
		.person("committee2", "LOAN_COMMITTEE")
		.person("checker1", "PAYMENTS_CHECKER");

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private JsonMapper mapper;

	@Autowired
	private JdbcClient jdbc;

	private String lendingService;

	@DynamicPropertySource
	static void useTestProvider(DynamicPropertyRegistry registry) {
		provider.serverSettings().forEach((name, value) -> registry.add(name, () -> value));
	}

	@BeforeEach
	void registerLendingAndPublishTheLoanWorkflow() throws Exception {
		lendingService = service("lending-service");
		if (jdbc.sql("select count(*) from client_service").query(Integer.class).single() > 0) {
			return;
		}
		String admin = person("admin");
		ok(post(admin, "/clients", Map.of("clientKey", "lending", "oauthClientId", "lending-service", "ownerRole",
				"LENDING_OWNER")));
		String file = new ClassPathResource("workflows/loan-application.yaml").getContentAsString(UTF_8);
		String loan = "/clients/lending/workflows/loan-application";
		int version = ok(mvc.post().uri("/api/v1" + loan + "/drafts")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + person("lending-owner"))
			.contentType(MediaType.parseMediaType("application/yaml"))
			.content(file)
			.exchange()).path("version").asInt();
		ok(post(admin, loan + "/versions/" + version + "/publish", Map.of()));
	}

	@Test
	void peopleFinishALoanAndNobodyActsWhereNotByStopsThem() {
		String loan = startLoan();

		// The starter is a loan officer too, so only notBy stops them.
		refused(act(person("officer1"), loan, 1, "accept", Map.of()), ErrorCode.NOT_ALLOWED_HERE);
		assertThat(ok(act(person("officer2"), loan, 1, "accept", Map.of())).path("state").asString())
			.isEqualTo("credit-review");

		String analyst = person("analyst");
		assertThat(ok(act(analyst, loan, 2, "done", Map.of("riskScore", 42))).path("state").asString())
			.isEqualTo("committee");
		// The analyst is on the committee as well, but reviewed this loan.
		refused(act(analyst, loan, 4, "approve", Map.of()), ErrorCode.NOT_ALLOWED_HERE);

		ok(act(person("committee1"), loan, 4, "approve", Map.of()));
		JsonNode end = ok(act(person("committee2"), loan, 4, "approve", Map.of()));
		assertThat(end.path("state").asString()).isEqualTo("approved");
		assertThat(end.path("status").asString()).isEqualTo("DELIVERING");
	}

	@Test
	void rolesComeFromTheToken() {
		refused(act(person("manager"), startLoan(), 1, "accept", Map.of()), ErrorCode.ROLE_MISSING);
		refused(act(person("checker1"), startLoan(), 1, "accept", Map.of()), ErrorCode.NOT_FOUND);
	}

	@Test
	void aServiceCannotActForAPerson() {
		refused(act(lendingService, startLoan(), 1, "accept", Map.of()), ErrorCode.NOT_PERMITTED);
	}

	@Test
	void onlyARegisteredServiceCanStart() {
		refused(start(person("officer1")), ErrorCode.NOT_PERMITTED);
		refused(start(service("payments-service")), ErrorCode.NOT_PERMITTED);
	}

	private String startLoan() {
		return ok(start(lendingService)).path("instanceId").asString();
	}

	private MvcTestResult start(String token) {
		Map<String, Object> request = Map.of("workflow", "loan-application", "recordKey", "LOAN-" + UUID.randomUUID(),
				"starterId", "officer1", "data", Map.of("amount", 620000, "country", "SG"));
		return mvc.post().uri("/api/v1/instances")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.header("Idempotency-Key", UUID.randomUUID().toString())
			.contentType(MediaType.APPLICATION_JSON)
			.content(mapper.writeValueAsString(request))
			.exchange();
	}

	private MvcTestResult act(String token, String instance, int visit, String action, Map<String, Object> changes) {
		return post(token, "/instances/" + instance + "/actions",
				Map.of("visit", visit, "action", action, "changes", changes));
	}

	private MvcTestResult post(String token, String path, Object body) {
		return mvc.post().uri("/api/v1" + path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(mapper.writeValueAsString(body))
			.exchange();
	}

	private JsonNode ok(MvcTestResult result) {
		assertThat(result).hasStatus2xxSuccessful();
		return mapper.readTree(result.getResponse().getContentAsByteArray());
	}

	private static void refused(MvcTestResult result, ErrorCode code) {
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code.name());
	}

	private static String person(String id) {
		return provider.personToken(id);
	}

	private static String service(String clientId) {
		return provider.serviceToken(clientId);
	}

}
