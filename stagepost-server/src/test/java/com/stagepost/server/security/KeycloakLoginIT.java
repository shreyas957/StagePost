package com.stagepost.server.security;

import java.io.IOException;
import java.net.CookieHandler;
import java.net.HttpCookie;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.stagepost.core.client.ClientService;
import com.stagepost.core.client.ClientServiceRepository;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * Signs in through a real Keycloak with the development realm, on pages and on the API. Needs Docker,
 * but no database or Kafka.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Testcontainers
@SpringBootTest(classes = KeycloakLoginIT.SampleApplication.class, webEnvironment = WebEnvironment.DEFINED_PORT,
		properties = "spring.docker.compose.enabled=false")
class KeycloakLoginIT {

	private static final int KEYCLOAK_PORT = freePort();

	private static final int SERVER_PORT = freePort();

	private static final String KEYCLOAK = "http://localhost:" + KEYCLOAK_PORT;

	private static final String SERVER = "http://localhost:" + SERVER_PORT;

	@Container
	static final GenericContainer<?> keycloak = KeycloakContainers.create(KEYCLOAK_PORT, SERVER_PORT);

	private final HttpClient browser = HttpClient.newBuilder()
		.cookieHandler(new LocalhostCookies())
		.followRedirects(HttpClient.Redirect.NORMAL)
		.build();

	@MockitoBean
	private ClientServiceRepository clientServices;

	@DynamicPropertySource
	static void addresses(DynamicPropertyRegistry registry) {
		registry.add("server.port", () -> SERVER_PORT);
		registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> KEYCLOAK + "/realms/stagepost");
		registry.add("spring.security.oauth2.client.provider.stagepost.issuer-uri",
				() -> KEYCLOAK + "/realms/stagepost");
	}

	@Test
	void personSignsInOnAPage() throws Exception {
		HttpResponse<String> page = signIn("officer1", "secret");
		assertThat(page.uri()).hasToString(SERVER + "/page?continue");
		assertThat(page.body()).startsWith("PERSON 00000000-0000-4000-8000-000000000001 [LOAN_OFFICER] Olivia Officer");
	}

	@Test
	void pagesRefuseAFormWithoutTheCsrfToken() throws Exception {
		String csrf = signIn("officer1", "secret").body().replaceAll("(?s).*csrf=", "");
		assertThat(post(SERVER + "/page", Map.of()).statusCode()).isEqualTo(403);
		assertThat(post(SERVER + "/page", Map.of("_csrf", csrf)).statusCode()).isEqualTo(200);
	}

	@Test
	void signingOutAlsoEndsTheLoginAtKeycloak() throws Exception {
		String csrf = signIn("officer1", "secret").body().replaceAll("(?s).*csrf=", "");
		post(SERVER + "/logout", Map.of("_csrf", csrf));
		assertThat(get(SERVER + "/page").uri()).asString().startsWith(KEYCLOAK);
	}

	@Test
	void theBrowserSessionDoesNotOpenTheApi() throws Exception {
		signIn("officer1", "secret");
		assertThat(get(SERVER + "/api/caller").statusCode()).isEqualTo(401);
	}

	@Test
	void personOnTheApi() throws Exception {
		String token = token(Map.of("grant_type", "password", "client_id", "stagepost-dev", "username", "analyst",
				"password", "secret"));
		assertThat(callApi(token)).startsWith("PERSON 00000000-0000-4000-8000-000000000003 ")
			.contains("CREDIT_ANALYST", "LOAN_COMMITTEE");
	}

	@Test
	void serviceOnTheApi() throws Exception {
		given(clientServices.findByOauthClientId("lending-service"))
			.willReturn(Optional.of(mock(ClientService.class)));
		String token = token(Map.of("grant_type", "client_credentials", "client_id", "lending-service",
				"client_secret", "lending-service-dev-secret"));
		assertThat(callApi(token)).isEqualTo("CLIENT lending-service []");
	}

	private HttpResponse<String> signIn(String username, String password) throws Exception {
		HttpResponse<String> form = get(SERVER + "/page");
		assertThat(form.uri()).asString().startsWith(KEYCLOAK).contains("code_challenge_method=S256");
		Matcher action = Pattern.compile("action=\"([^\"]+)\"").matcher(form.body());
		assertThat(action.find()).isTrue();
		return post(action.group(1).replace("&amp;", "&"), Map.of("username", username, "password", password));
	}

	private String callApi(String token) throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create(SERVER + "/api/caller"))
			.header("Authorization", "Bearer " + token)
			.build();
		return browser.send(request, BodyHandlers.ofString()).body();
	}

	private String token(Map<String, String> form) throws Exception {
		String body = post(KEYCLOAK + "/realms/stagepost/protocol/openid-connect/token", form).body();
		Matcher token = Pattern.compile("\"access_token\":\"([^\"]+)\"").matcher(body);
		assertThat(token.find()).isTrue();
		return token.group(1);
	}

	private HttpResponse<String> get(String address) throws Exception {
		return browser.send(HttpRequest.newBuilder(URI.create(address)).header("Accept", "text/html").build(),
				BodyHandlers.ofString());
	}

	private HttpResponse<String> post(String address, Map<String, String> form) throws Exception {
		String body = form.entrySet()
			.stream()
			.map(field -> field.getKey() + "=" + URLEncoder.encode(field.getValue(), StandardCharsets.UTF_8))
			.collect(Collectors.joining("&"));
		return browser.send(HttpRequest.newBuilder(URI.create(address))
			.header("Content-Type", "application/x-www-form-urlencoded")
			.header("Accept", "text/html")
			.POST(BodyPublishers.ofString(body))
			.build(), BodyHandlers.ofString());
	}

	private static int freePort() {
		try (ServerSocket socket = new ServerSocket(0)) {
			return socket.getLocalPort();
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

	/**
	 * Keycloak's cookies are marked as secure. Browsers still send those to http://localhost, which Java's
	 * own CookieManager does not.
	 */
	private static final class LocalhostCookies extends CookieHandler {

		private final Map<String, String> cookies = new ConcurrentHashMap<>();

		@Override
		public Map<String, List<String>> get(URI uri, Map<String, List<String>> requestHeaders) {
			return Map.of("Cookie",
					List.of(cookies.entrySet()
						.stream()
						.map(cookie -> cookie.getKey() + "=" + cookie.getValue())
						.collect(Collectors.joining("; "))));
		}

		@Override
		public void put(URI uri, Map<String, List<String>> responseHeaders) {
			for (String header : responseHeaders.getOrDefault("set-cookie", List.of())) {
				HttpCookie cookie = HttpCookie.parse(header).getFirst();
				if (cookie.getMaxAge() == 0) {
					cookies.remove(cookie.getName());
				}
				else {
					cookies.put(cookie.getName(), cookie.getValue());
				}
			}
		}

	}

	// Not a @SpringBootConfiguration: other tests in this package would find it and use it.
	@EnableAutoConfiguration(excludeName = { "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
			"org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration" })
	@Import({ SecurityConfiguration.class, SecurityContextCurrentCaller.class, SamplePage.class })
	static class SampleApplication {

	}

	@RestController
	static class SamplePage {

		private final CurrentCaller currentCaller;

		SamplePage(CurrentCaller currentCaller) {
			this.currentCaller = currentCaller;
		}

		@GetMapping("/api/caller")
		String api() {
			Caller caller = currentCaller.get();
			return caller.type() + " " + caller.id() + " " + caller.roles();
		}

		@GetMapping("/page")
		String page(Principal principal, CsrfToken csrf) {
			return api() + " " + principal.getName() + "\ncsrf=" + csrf.getToken();
		}

		@PostMapping("/page")
		void change() {
		}

	}

}
