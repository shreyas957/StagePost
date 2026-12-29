package com.stagepost.sdk.login;

import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;

/**
 * Signs in with OAuth2 client credentials and sends the token as a bearer token. Tokens are kept until
 * shortly before they expire.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class OAuth2ServiceLogin implements ServiceLogin {

	/** Name of the registration under {@code spring.security.oauth2.client.registration}. */
	public static final String REGISTRATION = "stagepost";

	private static final String PRINCIPAL = "stagepost-sdk";

	private final OAuth2AuthorizedClientManager clients;

	private final OAuth2AuthorizedClientService tokens;

	/**
	 * @param clients gets the tokens
	 * @param tokens where {@code clients} keeps them
	 */
	public OAuth2ServiceLogin(OAuth2AuthorizedClientManager clients, OAuth2AuthorizedClientService tokens) {
		this.clients = clients;
		this.tokens = tokens;
	}

	@Override
	public void addTo(HttpHeaders headers) {
		OAuth2AuthorizedClient client = this.clients
			.authorize(OAuth2AuthorizeRequest.withClientRegistrationId(REGISTRATION).principal(PRINCIPAL).build());
		if (client == null) {
			throw new IllegalStateException("The OAuth2 registration '" + REGISTRATION
					+ "' must use authorization-grant-type=client_credentials");
		}
		headers.setBearerAuth(client.getAccessToken().getTokenValue());
	}

	/** Providers can end a token early, for example with new signing keys. */
	@Override
	public void refused() {
		this.tokens.removeAuthorizedClient(REGISTRATION, PRINCIPAL);
	}

}
