package com.stagepost.server.security;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Reads the {@link Caller} that the login stored in Spring Security's context: as the principal itself for
 * requests with a token, inside a {@link SignedInPerson} on pages.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component
class SecurityContextCurrentCaller implements CurrentCaller {

	@Override
	public Caller get() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		Object principal = (authentication != null) ? authentication.getPrincipal() : null;
		if (principal instanceof SignedInPerson person) {
			return person.getCaller();
		}
		if (principal instanceof Caller caller) {
			return caller;
		}
		throw new AuthenticationCredentialsNotFoundException("Nobody is signed in");
	}

}
