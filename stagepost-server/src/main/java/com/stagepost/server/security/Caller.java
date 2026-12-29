package com.stagepost.server.security;

import java.io.Serializable;
import java.util.Set;

/**
 * Who sent the current request. Roles are the names from the login, unchanged; StagePost does not
 * manage them. Serializable because it is part of the browser session.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record Caller(String id, CallerType type, Set<String> roles, String oauthClientId)
		implements Serializable {

	public Caller {
		roles = Set.copyOf(roles);
	}

	public static Caller person(String id, Set<String> roles) {
		return new Caller(id, CallerType.PERSON, roles, null);
	}

	/** An application never has roles, so it can never take an action in a workflow. */
	public static Caller client(String id, String oauthClientId) {
		return new Caller(id, CallerType.CLIENT, Set.of(), oauthClientId);
	}

}
