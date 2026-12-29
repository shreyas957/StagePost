package com.stagepost.server.security;

import java.util.List;
import java.util.Map;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;

/**
 * Test code only: ways in which real login providers differ while all follow the standards. StagePost must
 * work with each by settings alone.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public enum TokenLayout {

	/** The simplest one. */
	TOP_LEVEL_LIST("roles", "sub", "azp", SignatureAlgorithm.RS256, "JWT"),

	/** Roles deep inside, for the pages only in the user info. Access tokens as in RFC 9068. */
	NESTED_PATH("access.staff.roles", "sub", "client_id", SignatureAlgorithm.RS256, "at+jwt"),

	/**
	 * A claim named like a web address, another {@code sub} for the same person in every application, other
	 * signatures, and no way to sign out at the provider.
	 */
	NAMESPACED_CLAIM("https://login.example.com/roles", "oid", "cid", SignatureAlgorithm.ES256, "at+jwt");

	final String rolesClaim;

	final String personIdClaim;

	final String clientIdClaim;

	final SignatureAlgorithm algorithm;

	final String accessTokenType;

	TokenLayout(String rolesClaim, String personIdClaim, String clientIdClaim, SignatureAlgorithm algorithm,
			String accessTokenType) {
		this.rolesClaim = rolesClaim;
		this.personIdClaim = personIdClaim;
		this.clientIdClaim = clientIdClaim;
		this.algorithm = algorithm;
		this.accessTokenType = accessTokenType;
	}

	Map<String, Object> roles(List<String> roles) {
		return (this == NESTED_PATH) ? Map.of("access", Map.of("staff", Map.of("roles", roles)))
				: Map.of(rolesClaim, roles);
	}

	boolean rolesOnlyInUserInfo() {
		return this == NESTED_PATH;
	}

	boolean canSignOut() {
		return this != NAMESPACED_CLAIM;
	}

	String subject(String person, String client) {
		return (this == NAMESPACED_CLAIM) ? person + "-in-" + client : person;
	}

}
