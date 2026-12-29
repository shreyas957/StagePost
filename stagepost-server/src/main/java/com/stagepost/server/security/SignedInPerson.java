package com.stagepost.server.security;

import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.util.StringUtils;

/**
 * A person signed in to the pages, kept in the browser session. The roles are those of the moment of
 * the login.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class SignedInPerson extends DefaultOidcUser {

	private static final long serialVersionUID = 1L;

	private final Caller caller;

	SignedInPerson(Caller caller, OidcIdToken idToken, OidcUserInfo userInfo) {
		super(AuthorityUtils.NO_AUTHORITIES, idToken, userInfo);
		this.caller = caller;
	}

	Caller getCaller() {
		return caller;
	}

	/** The name to show on pages. Never recognise a person by it; that is what {@link Caller#id()} is for. */
	@Override
	public String getName() {
		if (StringUtils.hasText(getFullName())) {
			return getFullName();
		}
		return StringUtils.hasText(getPreferredUsername()) ? getPreferredUsername() : getSubject();
	}

}
