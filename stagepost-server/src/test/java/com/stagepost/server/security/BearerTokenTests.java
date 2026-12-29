package com.stagepost.server.security;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import com.nimbusds.jwt.JWTClaimsSet;
import com.stagepost.api.ErrorCode;
import com.stagepost.core.client.ClientService;
import com.stagepost.core.client.ClientServiceRepository;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * Checks tokens on the API against {@link TestLoginProvider}. Needs no database, Kafka or Docker.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@WebMvcTest(BearerTokenTests.SampleController.class)
@Import({ SecurityConfiguration.class, SecurityContextCurrentCaller.class, BearerTokenTests.SampleController.class })
class BearerTokenTests {

	private static final TestLoginProvider provider = new TestLoginProvider(TokenLayout.TOP_LEVEL_LIST);

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private SampleController controller;

	@MockitoBean
	private ClientServiceRepository clientServices;

	@DynamicPropertySource
	static void useTestProvider(DynamicPropertyRegistry registry) {
		registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", provider::issuer);
	}

	@Test
	void personWithRoles() {
		assertThat(send(provider.token(claims -> claims.claim("roles",
				List.of("LOAN_OFFICER", "loan-viewer")))))
			.hasStatusOk();
		assertThat(controller.caller)
			.isEqualTo(new Caller("person-01", CallerType.PERSON, Set.of("LOAN_OFFICER", "loan-viewer"), null));
	}

	@Test
	void personWithoutRoles() {
		assertThat(send(provider.token(claims -> {
		}))).hasStatusOk();
		assertThat(controller.caller).isEqualTo(Caller.person("person-01", Set.of()));
	}

	@Test
	void registeredServiceNeverHasRoles() {
		given(clientServices.findByOauthClientId("lending-service")).willReturn(Optional.of(mock(ClientService.class)));
		assertThat(send(provider.token(claims -> claims.claim("azp", "lending-service")
			.claim("roles", List.of("LOAN_OFFICER"))))).hasStatusOk();
		assertThat(controller.caller).isEqualTo(Caller.client("lending-service", "lending-service"));
	}

	@Test
	void wrongSignature() {
		assertRefused(provider.forgedToken(claims -> {
		}));
	}

	@Test
	void expired() {
		assertRefused(provider.token(claims -> claims.expirationTime(Date.from(Instant.now().minusSeconds(120)))));
	}

	@Test
	void madeForAnotherApplication() {
		assertRefused(provider.token(claims -> claims.audience("another-application")));
	}

	@Test
	void withoutAnAudience() {
		assertRefused(provider.token(claims -> claims.audience((String) null)));
	}

	@Test
	void fromAnotherIssuer() {
		assertRefused(provider.token(claims -> claims.issuer("https://login.example.com")));
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "JWT", "at+jwt", "application/at+jwt" })
	void everyStandardTypeOfAccessToken(String type) {
		assertThat(send(provider.tokenOfType(type))).hasStatusOk();
	}

	@Test
	void anotherTypeOfToken() {
		assertRefused(provider.tokenOfType("logout+jwt"));
	}

	@Test
	void withoutTheClientThatAskedForIt() {
		assertRefused(provider.token(claims -> claims.claim("azp", null)));
	}

	@Test
	void withoutAPerson() {
		assertRefused(provider.token(claims -> claims.subject(null)));
	}

	@Test
	void notATokenAtAll() {
		assertRefused("nonsense");
	}

	@Test
	void noToken() {
		MvcTestResult result = mvc.post().uri("/api/caller").exchange();
		assertNotSignedIn(result);
		String metadata = "http://localhost/.well-known/oauth-protected-resource";
		assertThat(result).headers()
			.hasValue(HttpHeaders.WWW_AUTHENTICATE, "Bearer resource_metadata=\"" + metadata + "\"");
		assertThat(mvc.get().uri(metadata)).hasStatusOk();
	}

	private MvcTestResult send(String token) {
		return mvc.post().uri("/api/caller").header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

	private void assertRefused(String token) {
		assertNotSignedIn(send(token));
	}

	private static void assertNotSignedIn(MvcTestResult result) {
		assertThat(result).hasStatus(401).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(ErrorCode.NOT_SIGNED_IN.name());
	}

	/** Another provider, reached by changing nothing but settings. */
	@Nested
	@TestPropertySource(properties = { "stagepost.security.roles-claim=access.roles",
			"stagepost.security.person-id-claim=oid", "stagepost.security.client-id-claim=client_id" })
	class OtherSettings {

		@Test
		void rolesInsideAnotherClaim() {
			assertCaller(claims -> claims.claim("access", Map.of("roles", List.of("LOAN_OFFICER"))), Set.of("LOAN_OFFICER"));
		}

		@Test
		void rolesInAnotherPlaceAreNotRead() {
			assertCaller(claims -> claims.claim("roles", List.of("LOAN_OFFICER")), Set.of());
		}

		private void assertCaller(Consumer<JWTClaimsSet.Builder> changes, Set<String> roles) {
			assertThat(send(provider.token(claims -> {
				claims.claim("azp", null).claim("client_id", "some-web-app").claim("oid", "same-everywhere");
				changes.accept(claims);
			}))).hasStatusOk();
			assertThat(controller.caller).isEqualTo(Caller.person("same-everywhere", roles));
		}

	}

	@RestController
	static class SampleController {

		private final CurrentCaller currentCaller;

		private Caller caller;

		SampleController(CurrentCaller currentCaller) {
			this.currentCaller = currentCaller;
		}

		@PostMapping("/api/caller")
		void remember() {
			caller = currentCaller.get();
		}

	}

}
