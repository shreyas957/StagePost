package com.stagepost.server.security;

import com.stagepost.core.client.ClientServiceRepository;

import org.springframework.context.annotation.Lazy;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.util.StringUtils;

/**
 * Turns an access token, already checked by Spring Security, into a {@link Caller}. A token belongs to
 * a calling service when its OAuth client is registered in StagePost, and to a person otherwise.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class BearerTokenReader {

	private final SecuritySettings settings;

	private final ClaimsReader claims;

	private final ClientServiceRepository clientServices;

	// Lazy, so that tests with the header login need no repository.
	BearerTokenReader(SecuritySettings settings, ClaimsReader claims,
			@Lazy ClientServiceRepository clientServices) {
		this.settings = settings;
		this.claims = claims;
		this.clientServices = clientServices;
	}

	AbstractAuthenticationToken read(Jwt token) {
		return UsernamePasswordAuthenticationToken.authenticated(readCaller(token), null,
				AuthorityUtils.NO_AUTHORITIES);
	}

	private Caller readCaller(Jwt token) {
		// Without the client ID, a calling service could pass as a person.
		if (!(token.getClaims().get(settings.clientIdClaim()) instanceof String clientId)
				|| !StringUtils.hasText(clientId)) {
			throw missing(settings.clientIdClaim());
		}
		if (clientServices.findByOauthClientId(clientId).isPresent()) {
			return Caller.client(clientId, clientId);
		}
		return claims.readPerson(token.getClaims()).orElseThrow(() -> missing(settings.personIdClaim()));
	}

	private static InvalidBearerTokenException missing(String claim) {
		return new InvalidBearerTokenException("The token has no claim '" + claim + "'");
	}

}
