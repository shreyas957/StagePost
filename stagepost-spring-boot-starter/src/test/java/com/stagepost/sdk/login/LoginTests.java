package com.stagepost.sdk.login;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.stagepost.sdk.FakeStagePost;
import com.stagepost.sdk.config.StagePostAutoConfiguration;
import com.stagepost.sdk.start.StartFailedException;
import com.stagepost.sdk.start.WorkflowStart;
import com.stagepost.sdk.start.Workflows;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/**
 * The application's own login and the starter's ID, with standard Spring Security settings.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class LoginTests {

	private FakeStagePost server;

	private ApplicationContextRunner app;

	@BeforeEach
	void startServer() throws IOException {
		this.server = new FakeStagePost();
		this.app = new ApplicationContextRunner()
			.withConfiguration(AutoConfigurations.of(StagePostAutoConfiguration.class, JacksonAutoConfiguration.class,
					RestClientAutoConfiguration.class, OAuth2ClientAutoConfiguration.class))
			.withPropertyValues("stagepost.url=" + this.server.url(), "stagepost.client-key=lending",
					"stagepost.listener-enabled=false");
	}

	@AfterEach
	void cleanUp() {
		SecurityContextHolder.clearContext();
		this.server.close();
	}

	private ApplicationContextRunner withRegistration() {
		String registration = "spring.security.oauth2.client.registration.stagepost.";
		return this.app.withPropertyValues(registration + "client-id=lending-service",
				registration + "client-secret=secret", registration + "authorization-grant-type=client_credentials",
				"spring.security.oauth2.client.provider.stagepost.token-uri=" + this.server.url() + "/token");
	}

	@Test
	void signsInWithClientCredentialsAndSendsThePersonsSub() {
		signIn(browserLogin());
		withRegistration().run(context -> {
			start(context.getBean(Workflows.class));
			assertThat(this.server.requests.getFirst().authorization()).isEqualTo("Bearer service-token");
			assertThat(this.server.requests.getFirst().body()).contains("\"starterId\":\"sub-anna\"");
		});
	}

	@Test
	void readsThePersonFromABearerToken() {
		Jwt token = Jwt.withTokenValue("token").header("alg", "none").subject("sub-anna").claim("oid", "oid-anna").build();
		signIn(new JwtAuthenticationToken(token, List.of()));
		withRegistration().run(context -> {
			start(context.getBean(Workflows.class));
			assertThat(this.server.requests.getFirst().body()).contains("\"starterId\":\"sub-anna\"");
		});
	}

	@Test
	void theClaimIsASetting() {
		signIn(browserLogin());
		withRegistration().withPropertyValues("stagepost.person-id-claim=oid").run(context -> {
			start(context.getBean(Workflows.class));
			assertThat(this.server.requests.getFirst().body()).contains("\"starterId\":\"oid-anna\"");
		});
	}

	@Test
	void sendsWhatElseTheProviderNeedsForAToken() {
		signIn(browserLogin());
		withRegistration().withPropertyValues("stagepost.token-parameters.audience=https://stagepost.example.com")
			.run(context -> {
				start(context.getBean(Workflows.class));
				assertThat(this.server.tokenRequests.getFirst()).contains("grant_type=client_credentials",
						"audience=https%3A%2F%2Fstagepost.example.com");
			});
	}

	@Test
	void keepsTheTokenUntilStagePostRefusesIt() {
		signIn(browserLogin());
		withRegistration().run(context -> {
			Workflows workflows = context.getBean(Workflows.class);
			start(workflows);
			start(workflows);
			assertThat(this.server.tokenRequests).hasSize(1);
			this.server.answer(401, "{}");
			start(workflows);
			assertThat(this.server.tokenRequests).hasSize(2);
			assertThat(this.server.requests.get(3).key()).isEqualTo(this.server.requests.get(2).key());
		});
	}

	@Test
	void aLoginThatStaysRefusedIsReported() {
		signIn(browserLogin());
		this.server.answer(401, "{}").answer(401, "{}");
		withRegistration().run(context -> assertThatExceptionOfType(StartFailedException.class)
			.isThrownBy(() -> start(context.getBean(Workflows.class)))
			.withMessageContaining("401"));
		assertThat(this.server.requests).hasSize(2);
	}

	@Test
	void aLoginWithoutOpenIdConnectIsNotGuessed() {
		signIn(UsernamePasswordAuthenticationToken.authenticated("anna", null, List.of()));
		withRegistration().run(context -> assertThatIllegalStateException()
			.isThrownBy(() -> start(context.getBean(Workflows.class)))
			.withMessageContaining("StarterIdProvider"));
	}

	@Test
	void withoutARegistrationTheMessageSaysWhatIsMissing() {
		signIn(browserLogin());
		this.app.run(context -> assertThatIllegalStateException()
			.isThrownBy(() -> start(context.getBean(Workflows.class)))
			.withMessageContaining("spring.security.oauth2.client.registration.stagepost"));
	}

	@Test
	void worksWithoutSpringSecurity() {
		this.app.withClassLoader(new FilteredClassLoader("org.springframework.security"))
			.withBean(ServiceLogin.class, () -> headers -> headers.set("X-Dev-Client", "lending"))
			.run(context -> {
				context.getBean(Workflows.class)
					.start(WorkflowStart.of("w").recordKey("1").data(Map.of()).starterId("anna"));
				assertThat(this.server.requests).hasSize(1);
			});
	}

	private static void start(Workflows workflows) {
		workflows.start(WorkflowStart.of("loan-application").recordKey("LOAN-1").data(Map.of("amount", 5)));
	}

	private static void signIn(Authentication login) {
		SecurityContextHolder.getContext().setAuthentication(login);
	}

	private static Authentication browserLogin() {
		OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(60),
				Map.of("sub", "sub-anna", "oid", "oid-anna"));
		return new OAuth2AuthenticationToken(new DefaultOidcUser(List.of(), token), List.of(), "team-login");
	}

}
