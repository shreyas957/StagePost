package com.stagepost.server.security;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.Stream;

import com.stagepost.core.client.ClientService;
import com.stagepost.core.client.ClientServiceRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * Login on pages and on the API with login providers that differ in everything the standards leave open.
 * Only settings change between them. Needs no database, Kafka or Docker.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@ParameterizedClass
@EnumSource
class AnyProviderTests {

	private final TokenLayout layout;

	private final TestLoginProvider provider;

	private final HttpClient browser = HttpClient.newBuilder()
		.cookieHandler(new CookieManager())
		.followRedirects(HttpClient.Redirect.NORMAL)
		.build();

	private ConfigurableApplicationContext application;

	private String server;

	AnyProviderTests(TokenLayout layout) {
		this.layout = layout;
		this.provider = new TestLoginProvider(layout).person("anna", "LOAN_OFFICER", "loan viewer");
	}

	@BeforeEach
	void startServer() {
		application = new SpringApplicationBuilder(SampleApplication.class)
			.properties("spring.docker.compose.enabled=false")
			.run(Stream
				.concat(Stream.of("--server.port=0"),
						provider.serverSettings()
							.entrySet()
							.stream()
							.map(setting -> "--" + setting.getKey() + "=" + setting.getValue()))
				.toArray(String[]::new));
		server = "http://localhost:" + ((WebServerApplicationContext) application).getWebServer().getPort();
	}

	@AfterEach
	void stopServer() {
		application.close();
	}

	@Test
	void aPersonSignsInOnAPage() throws Exception {
		provider.signIn("anna");
		HttpResponse<String> page = get("/page");
		assertThat(page.uri()).hasToString(server + "/page?continue");
		assertThat(page.body()).startsWith("PERSON anna [LOAN_OFFICER, loan viewer] Name of anna");
	}

	@Test
	void nobodySeesAPageWithoutALogin() throws Exception {
		assertThat(get("/page").uri()).asString()
			.startsWith(provider.issuer() + "/authorize")
			.contains("code_challenge_method=S256");
	}

	@Test
	void aFormNeedsTheCsrfToken() throws Exception {
		String csrf = signInAndGetCsrfToken();
		assertThat(post("/page", "").statusCode()).isEqualTo(403);
		assertThat(post("/page", csrf).statusCode()).isEqualTo(200);
	}

	@Test
	void signingOutDoesNotSignInAgainAtOnce() throws Exception {
		HttpResponse<String> after = post("/logout", signInAndGetCsrfToken());
		assertThat(after.uri()).asString()
			.startsWith(layout.canSignOut() ? provider.issuer() + "/authorize" : server + "/signed-out");
	}

	@Test
	void theBrowserSessionDoesNotOpenTheApi() throws Exception {
		signInAndGetCsrfToken();
		assertThat(get("/api/caller").statusCode()).isEqualTo(401);
	}

	@Test
	void aPersonIsTheSameOnTheApi() throws Exception {
		assertThat(callApi(provider.personToken("anna"))).isEqualTo("PERSON anna [LOAN_OFFICER, loan viewer]");
	}

	@Test
	void aRegisteredServiceOnTheApi() throws Exception {
		assertThat(callApi(provider.serviceToken("lending-service"))).isEqualTo("CLIENT lending-service []");
	}

	private String signInAndGetCsrfToken() throws Exception {
		provider.signIn("anna");
		return get("/page").body().replaceAll("(?s).*csrf=", "");
	}

	private String callApi(String token) throws Exception {
		return browser.send(HttpRequest.newBuilder(URI.create(server + "/api/caller"))
			.header("Authorization", "Bearer " + token)
			.build(), BodyHandlers.ofString()).body();
	}

	private HttpResponse<String> get(String path) throws Exception {
		return browser.send(HttpRequest.newBuilder(URI.create(server + path)).header("Accept", "text/html").build(),
				BodyHandlers.ofString());
	}

	private HttpResponse<String> post(String path, String csrf) throws Exception {
		return browser.send(HttpRequest.newBuilder(URI.create(server + path))
			.header("Content-Type", "application/x-www-form-urlencoded")
			.header("Accept", "text/html")
			.POST(BodyPublishers.ofString("_csrf=" + URLEncoder.encode(csrf, StandardCharsets.UTF_8)))
			.build(), BodyHandlers.ofString());
	}

	// Not a @SpringBootConfiguration: other tests in this package would find it and use it.
	@EnableAutoConfiguration(excludeName = { "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
			"org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration" })
	@Import({ SecurityConfiguration.class, SecurityContextCurrentCaller.class, SamplePage.class })
	static class SampleApplication {

		@Bean
		ClientServiceRepository clientServices() {
			ClientServiceRepository clientServices = mock();
			given(clientServices.findByOauthClientId("lending-service"))
				.willReturn(Optional.of(mock(ClientService.class)));
			return clientServices;
		}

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
			return caller.type() + " " + caller.id() + " " + new TreeSet<>(caller.roles());
		}

		@GetMapping("/page")
		String page(Principal principal, CsrfToken csrf) {
			return api() + " " + principal.getName() + "\ncsrf=" + csrf.getToken();
		}

		@PostMapping("/page")
		void change() {
		}

		@GetMapping("/signed-out")
		String signedOut() {
			return "Signed out";
		}

	}

}
