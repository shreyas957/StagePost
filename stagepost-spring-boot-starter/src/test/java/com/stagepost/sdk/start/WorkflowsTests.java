package com.stagepost.sdk.start;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.stagepost.api.ErrorCode;
import com.stagepost.api.instance.InstanceAnswer;
import com.stagepost.sdk.FakeStagePost;
import com.stagepost.sdk.config.StagePostAutoConfiguration;
import com.stagepost.sdk.login.ServiceLogin;
import com.stagepost.sdk.login.StarterIdProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.http.client.autoconfigure.HttpClientAutoConfiguration;
import org.springframework.boot.http.client.autoconfigure.imperative.ImperativeHttpClientAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/**
 * Starting a workflow against a fake server.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class WorkflowsTests {

	private FakeStagePost server;

	private ApplicationContextRunner app;

	@BeforeEach
	void startServer() throws IOException {
		this.server = new FakeStagePost();
		this.app = new ApplicationContextRunner()
			.withConfiguration(AutoConfigurations.of(StagePostAutoConfiguration.class, JacksonAutoConfiguration.class,
					HttpClientAutoConfiguration.class, ImperativeHttpClientAutoConfiguration.class,
					RestClientAutoConfiguration.class))
			.withPropertyValues("stagepost.url=" + this.server.url(), "stagepost.client-key=lending",
					"stagepost.listener-enabled=false", "stagepost.read-timeout=300ms")
			.withBean(ServiceLogin.class, () -> headers -> headers.setBearerAuth("test"))
			.withBean(StarterIdProvider.class, () -> () -> "user-officer-01");
	}

	@AfterEach
	void stopServer() {
		this.server.close();
	}

	@Test
	void sendsTheWholeStart() {
		this.app.run(context -> {
			InstanceAnswer answer = context.getBean(Workflows.class)
				.start(WorkflowStart.of("loan-application")
					.recordKey("LOAN-1")
					.pageUrl("https://lending.example.com/LOAN-1")
					.changing(new Loan(new BigDecimal("1.10"), LocalDate.of(2026, 1, 2)), 7)
					.data(new Loan(new BigDecimal("620000.50"), LocalDate.of(2026, 12, 29))));
			assertThat(answer.instanceId()).hasToString("0c9a7c1e-52b4-4f0e-8c55-3f7d6a1b9e24");
			assertThat(answer.state()).isEqualTo("check");
			FakeStagePost.Request request = this.server.requests.getFirst();
			assertThat(request.authorization()).isEqualTo("Bearer test");
			assertThat(UUID.fromString(request.key())).isNotNull();
			assertThat(request.body()).contains("620000.50").contains("1.10");
			JSONAssert.assertEquals("""
					{"workflow":"loan-application","recordKey":"LOAN-1","starterId":"user-officer-01",
					 "pageUrl":"https://lending.example.com/LOAN-1","baseVersion":"7",
					 "previousData":{"amount":1.10,"startsOn":"2026-01-02"},
					 "data":{"amount":620000.50,"startsOn":"2026-12-29"}}""", request.body(), true);
		});
	}

	@Test
	void onlyTheRecordFollowsTheApplicationsJsonRules() {
		this.app.withPropertyValues("spring.jackson.property-naming-strategy=SNAKE_CASE").run(context -> {
			context.getBean(Workflows.class).start(loan());
			assertThat(this.server.requests.getFirst().body()).contains("\"recordKey\"").contains("\"starts_on\"");
		});
	}

	@Test
	void repeatsWithTheSameKeyAfterATimeout() {
		this.server.answerLate(1000);
		this.app.run(context -> {
			assertThat(context.getBean(Workflows.class).start(loan()).status()).isEqualTo("RUNNING");
			assertThat(this.server.requests).hasSize(2);
			assertThat(this.server.requests.get(0)).isEqualTo(this.server.requests.get(1));
		});
	}

	@Test
	void everyStartHasItsOwnKeyUnlessOneIsGiven() {
		this.app.run(context -> {
			Workflows workflows = context.getBean(Workflows.class);
			workflows.start(loan());
			workflows.start(loan());
			workflows.start(loan().idempotencyKey("mine"));
			assertThat(this.server.requests).extracting(FakeStagePost.Request::key).doesNotHaveDuplicates()
				.last()
				.isEqualTo("mine");
		});
	}

	@Test
	void givesUpAfterThreeTries() {
		this.server.answer(503, "<html>").answer(502, "").answer(504, "").answer(201, FakeStagePost.STARTED);
		this.app.run(context -> {
			assertThatExceptionOfType(StartFailedException.class)
				.isThrownBy(() -> context.getBean(Workflows.class).start(loan()))
				.satisfies(ex -> assertThat(ex.code()).isNull());
			assertThat(this.server.requests).hasSize(3);
		});
	}

	@Test
	void givesUpWhenTheServerIsDown() {
		this.server.close();
		this.app.run(context -> assertThatExceptionOfType(StartFailedException.class)
			.isThrownBy(() -> context.getBean(Workflows.class).start(loan()))
			.withMessageContaining("after 3 tries"));
	}

	@Test
	void doesNotRepeatARefusal() {
		this.server.answer(409, """
				{"status":409,"code":"OPEN_INSTANCE_EXISTS","detail":"The record is already in a workflow",
				 "instanceId":"11111111-52b4-4f0e-8c55-3f7d6a1b9e24"}""");
		this.app.run(context -> {
			assertThatExceptionOfType(StartFailedException.class)
				.isThrownBy(() -> context.getBean(Workflows.class).start(loan()))
				.withMessageContaining("already in a workflow")
				.satisfies(ex -> {
					assertThat(ex.code()).isEqualTo(ErrorCode.OPEN_INSTANCE_EXISTS);
					assertThat(ex.openInstanceId()).hasToString("11111111-52b4-4f0e-8c55-3f7d6a1b9e24");
				});
			assertThat(this.server.requests).hasSize(1);
		});
	}

	@Test
	void aCodeFromANewerServerIsNotAProblem() {
		this.server.answer(422, "{\"code\":\"FROM_THE_FUTURE\"}");
		this.app.run(context -> assertThatExceptionOfType(StartFailedException.class)
			.isThrownBy(() -> context.getBean(Workflows.class).start(loan()))
			.withMessageContaining("FROM_THE_FUTURE")
			.satisfies(ex -> assertThat(ex.code()).isNull()));
	}

	@Test
	void needsAStarter() {
		this.app.withBean("nobody", StarterIdProvider.class, () -> () -> null, bean -> bean.setPrimary(true))
			.run(context -> {
				Workflows workflows = context.getBean(Workflows.class);
				assertThatIllegalStateException().isThrownBy(() -> workflows.start(loan()))
					.withMessageContaining("no person is signed in");
				assertThat(this.server.requests).isEmpty();
				workflows.start(loan().starterId("batch-owner"));
				assertThat(this.server.requests.getFirst().body()).contains("batch-owner");
			});
	}

	@Test
	void refusesDataThatIsNotAnObjectWithoutShowingIt() {
		this.app.run(context -> assertThatIllegalArgumentException()
			.isThrownBy(() -> context.getBean(Workflows.class).start(loan().data("secret-value")))
			.withMessageNotContaining("secret-value"));
	}

	@Test
	void refusesAKeyThatAHeaderCannotCarry() {
		this.app.run(context -> {
			Workflows workflows = context.getBean(Workflows.class);
			// sent as "?", so two different keys would look the same to StagePost
			for (String key : List.of("LOAN-\u00e9", "LOAN-\u0142", "LOAN\n1", " ", "x".repeat(101))) {
				assertThatIllegalArgumentException().isThrownBy(() -> workflows.start(loan().idempotencyKey(key)))
					.withMessageContaining("idempotencyKey");
			}
			assertThat(this.server.requests).isEmpty();
		});
	}

	@Test
	void leavesTheApplicationsOwnRestClientBuilderAlone() {
		RestClient.Builder own = RestClient.builder().baseUrl("http://127.0.0.1:1");
		this.app.withBean("own", RestClient.Builder.class, () -> own).run(context -> {
			context.getBean(Workflows.class).start(loan());
			assertThat(this.server.requests).hasSize(1);
			assertThatExceptionOfType(ResourceAccessException.class)
				.isThrownBy(() -> own.build().get().uri("/api/v1/instances").retrieve().toBodilessEntity());
			assertThat(this.server.requests).hasSize(1);
		});
	}

	@Test
	void theApplicationMayHaveItsOwnBeanNamedWorkflows() {
		this.app.withAllowBeanDefinitionOverriding(false)
			.withBean("workflows", Object.class, Object::new)
			.run(context -> assertThat(context).hasNotFailed().hasSingleBean(Workflows.class));
	}

	private static WorkflowStart loan() {
		return WorkflowStart.of("loan-application")
			.recordKey("LOAN-1")
			.data(new Loan(BigDecimal.TEN, LocalDate.of(2026, 12, 29)));
	}

	record Loan(BigDecimal amount, LocalDate startsOn) {
	}

}
