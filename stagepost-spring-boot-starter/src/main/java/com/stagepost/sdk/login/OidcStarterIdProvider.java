package com.stagepost.sdk.login;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Reads the person's ID from a browser login (OpenID Connect) or from a bearer token. Never falls back to
 * a user name: StagePost would not recognise it, and {@code notBy: [STARTER]} would silently stop working.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class OidcStarterIdProvider implements StarterIdProvider {

	private final String claim;

	/**
	 * @param claim the claim that StagePost also uses as the person's ID, usually {@code sub}
	 */
	public OidcStarterIdProvider(String claim) {
		this.claim = claim;
	}

	@Override
	public String currentStarterId() {
		Authentication login = SecurityContextHolder.getContext().getAuthentication();
		Object principal = (login != null && login.isAuthenticated()) ? login.getPrincipal() : null;
		Object id = switch (principal) {
			case OAuth2AuthenticatedPrincipal person -> person.getAttribute(this.claim);
			case Jwt token -> token.getClaim(this.claim);
			case null, default -> null;
		};
		return (id != null) ? id.toString() : null;
	}

}
