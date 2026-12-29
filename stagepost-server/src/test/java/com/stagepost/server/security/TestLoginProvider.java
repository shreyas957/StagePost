package com.stagepost.server.security;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.factories.DefaultJWSSignerFactory;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.util.JSONObjectUtils;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;

/**
 * Test code only: a small OpenID Connect provider. It follows the standards, signs its tokens for real
 * and also makes wrong ones, so that login is tested without depending on one product or on Docker.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public final class TestLoginProvider {

	/** The secret of every application. */
	public static final String SECRET = "secret";

	private static final String KEY_ID = "test-key";

	private final TokenLayout layout;

	private final JWK key;

	private final JWK strangeKey;

	private final String issuer;

	private final Map<String, List<String>> people = new ConcurrentHashMap<>();

	/** Logins that wait for their code to be exchanged. */
	private final Map<String, Login> codes = new ConcurrentHashMap<>();

	private final Map<String, Login> accessTokens = new ConcurrentHashMap<>();

	/** Who sits at the browser, or null. */
	private volatile String signedIn;

	private record Login(String person, String client, String nonce, String challenge) {
	}

	public TestLoginProvider(TokenLayout layout) {
		this.layout = layout;
		this.key = newKey(layout.algorithm);
		this.strangeKey = newKey(layout.algorithm);
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
			this.issuer = "http://localhost:" + server.getAddress().getPort();
			server.createContext("/.well-known/openid-configuration", exchange -> answer(exchange, 200, metadata()));
			server.createContext("/keys",
					exchange -> answer(exchange, 200, new JWKSet(key.toPublicJWK()).toJSONObject()));
			server.createContext("/authorize", this::authorize);
			server.createContext("/token", this::exchangeForTokens);
			server.createContext("/userinfo", this::userInfo);
			server.createContext("/sign-out", this::signOut);
			server.start();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	public String issuer() {
		return issuer;
	}

	public String tokenUri() {
		return issuer + "/token";
	}

	/** What an operator of StagePost sets for this provider, and nothing else. */
	public Map<String, String> serverSettings() {
		String client = "spring.security.oauth2.client.registration.stagepost.";
		return Map.of("spring.security.oauth2.resourceserver.jwt.issuer-uri", issuer,
				"spring.security.oauth2.client.provider.stagepost.issuer-uri", issuer, client + "client-id",
				"stagepost-web", client + "client-secret", SECRET, "stagepost.security.roles-claim", layout.rolesClaim,
				"stagepost.security.person-id-claim", layout.personIdClaim, "stagepost.security.client-id-claim",
				layout.clientIdClaim, "stagepost.security.id-token-algorithm", layout.algorithm.getName());
	}

	/** Adds a person, whose ID is also their name. */
	public TestLoginProvider person(String id, String... roles) {
		people.put(id, List.of(roles));
		return this;
	}

	/** From now on the browser is used by this person. */
	public void signIn(String person) {
		signedIn = person;
	}

	/** An access token for StagePost's API. */
	public String personToken(String person) {
		return token(claims -> addPerson(claims, person, "some-web-app", true));
	}

	/**
	 * What a service gets for its client credentials. The claim for a person's ID is there too, so only the
	 * client tells services and people apart.
	 */
	public String serviceToken(String client) {
		return token(claims -> claims.subject(client)
			.claim(layout.personIdClaim, client)
			.claim(layout.clientIdClaim, client));
	}

	/** What another application learns about a person who signs in there. */
	public Map<String, Object> idTokenClaims(String person, String client) {
		JWTClaimsSet.Builder claims = newClaims().audience(client);
		addPerson(claims, person, client, true);
		return claims.build().getClaims();
	}

	/** A good access token for StagePost, except for what the test changes. */
	String token(Consumer<JWTClaimsSet.Builder> changes) {
		return accessToken(key, layout.accessTokenType, changes);
	}

	String tokenOfType(String type) {
		return accessToken(key, type, claims -> {
		});
	}

	/** Names the provider's key but is signed with another one. */
	String forgedToken(Consumer<JWTClaimsSet.Builder> changes) {
		return accessToken(strangeKey, layout.accessTokenType, changes);
	}

	private String accessToken(JWK signingKey, String type, Consumer<JWTClaimsSet.Builder> changes) {
		JWTClaimsSet.Builder claims = newClaims().subject("person-01")
			.audience("stagepost")
			.claim(layout.clientIdClaim, "some-web-app");
		changes.accept(claims);
		return sign(signingKey, type, claims.build());
	}

	private JWTClaimsSet.Builder newClaims() {
		Instant now = Instant.now();
		return new JWTClaimsSet.Builder().issuer(issuer)
			.issueTime(Date.from(now))
			.expirationTime(Date.from(now.plusSeconds(300)));
	}

	private void addPerson(JWTClaimsSet.Builder claims, String person, String client, boolean withRoles) {
		claims.subject(layout.subject(person, client)).claim(layout.personIdClaim, personId(person, client));
		if (withRoles) {
			layout.roles(people.get(person)).forEach(claims::claim);
		}
	}

	private String personId(String person, String client) {
		return layout.personIdClaim.equals("sub") ? layout.subject(person, client) : person;
	}

	private String sign(JWK signingKey, String type, JWTClaimsSet claims) {
		JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.parse(layout.algorithm.getName())).keyID(KEY_ID)
			.type((type != null) ? new JOSEObjectType(type) : null)
			.build();
		SignedJWT token = new SignedJWT(header, claims);
		try {
			token.sign(new DefaultJWSSignerFactory().createJWSSigner(signingKey, header.getAlgorithm()));
		}
		catch (JOSEException ex) {
			throw new IllegalStateException(ex);
		}
		return token.serialize();
	}

	private static JWK newKey(SignatureAlgorithm algorithm) {
		try {
			return (algorithm == SignatureAlgorithm.ES256) ? new ECKeyGenerator(Curve.P_256).keyID(KEY_ID).generate()
					: new RSAKeyGenerator(2048).keyID(KEY_ID).generate();
		}
		catch (JOSEException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private Map<String, Object> metadata() {
		Map<String, Object> metadata = new HashMap<>(Map.of("issuer", issuer, "authorization_endpoint",
				issuer + "/authorize", "token_endpoint", tokenUri(), "userinfo_endpoint", issuer + "/userinfo",
				"jwks_uri", issuer + "/keys", "response_types_supported", List.of("code"), "subject_types_supported",
				List.of("public"), "id_token_signing_alg_values_supported", List.of(layout.algorithm.getName())));
		if (layout.canSignOut()) {
			metadata.put("end_session_endpoint", issuer + "/sign-out");
		}
		return metadata;
	}

	private void authorize(HttpExchange exchange) throws IOException {
		Map<String, String> request = parse(exchange.getRequestURI().getRawQuery());
		if (signedIn == null) {
			answer(exchange, 200, Map.of("page", "Who are you?"));
			return;
		}
		String code = UUID.randomUUID().toString();
		codes.put(code, new Login(signedIn, request.get("client_id"), request.get("nonce"),
				request.get("code_challenge")));
		redirect(exchange, request.get("redirect_uri") + "?code=" + code + "&state="
				+ request.get("state").replace("=", "%3D"));
	}

	private void exchangeForTokens(HttpExchange exchange) throws IOException {
		Map<String, String> request = parse(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
		String client = clientWithTheRightSecret(exchange);
		if (client == null) {
			answer(exchange, 401, Map.of("error", "invalid_client"));
		}
		else if ("client_credentials".equals(request.get("grant_type"))) {
			answer(exchange, 200, tokens(serviceToken(client), null));
		}
		else {
			Login login = codes.remove(request.get("code"));
			if (login == null || !login.client().equals(client)
					|| !login.challenge().equals(challenge(request.get("code_verifier")))) {
				answer(exchange, 400, Map.of("error", "invalid_grant"));
				return;
			}
			JWTClaimsSet.Builder claims = newClaims().audience(client).claim("nonce", login.nonce());
			addPerson(claims, login.person(), client, !layout.rolesOnlyInUserInfo());
			// Opaque, as OpenID Connect allows: only the provider itself can read it.
			String access = UUID.randomUUID().toString();
			accessTokens.put(access, login);
			answer(exchange, 200, tokens(access, sign(key, "JWT", claims.build())));
		}
	}

	private static Map<String, Object> tokens(String access, String id) {
		Map<String, Object> tokens = new HashMap<>(
				Map.of("access_token", access, "token_type", "Bearer", "expires_in", 300));
		if (id != null) {
			tokens.put("id_token", id);
		}
		return tokens;
	}

	private void userInfo(HttpExchange exchange) throws IOException {
		Login login = accessTokens.get(exchange.getRequestHeaders().getFirst("Authorization").substring("Bearer ".length()));
		Map<String, Object> claims = new HashMap<>(layout.roles(people.get(login.person())));
		claims.put("sub", layout.subject(login.person(), login.client()));
		claims.put("name", "Name of " + login.person());
		answer(exchange, 200, claims);
	}

	private void signOut(HttpExchange exchange) throws IOException {
		signedIn = null;
		redirect(exchange, parse(exchange.getRequestURI().getRawQuery()).get("post_logout_redirect_uri"));
	}

	private static String clientWithTheRightSecret(HttpExchange exchange) {
		String header = exchange.getRequestHeaders().getFirst("Authorization");
		String[] login = new String(Base64.getDecoder().decode(header.substring("Basic ".length())),
				StandardCharsets.UTF_8).split(":", 2);
		return login[1].equals(SECRET) ? login[0] : null;
	}

	private static String challenge(String verifier) {
		try {
			return Base64.getUrlEncoder()
				.withoutPadding()
				.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static Map<String, String> parse(String form) {
		Map<String, String> fields = new HashMap<>();
		for (String field : form.split("&")) {
			String[] parts = field.split("=", 2);
			fields.put(parts[0], URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
		}
		return fields;
	}

	private static void redirect(HttpExchange exchange, String address) throws IOException {
		exchange.getResponseHeaders().add("Location", address);
		exchange.sendResponseHeaders(302, -1);
		exchange.close();
	}

	private static void answer(HttpExchange exchange, int status, Map<String, Object> json) throws IOException {
		byte[] body = JSONObjectUtils.toJSONString(json).getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, body.length);
		exchange.getResponseBody().write(body);
		exchange.close();
	}

}
