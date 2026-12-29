package com.stagepost.server.security;

/**
 * The only way for the rest of the server to ask who is calling, whatever kind of login is used.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public interface CurrentCaller {

	/**
	 * Returns the caller of the current request.
	 * @throws org.springframework.security.core.AuthenticationException if nobody is signed in,
	 * which becomes a 401 answer
	 */
	Caller get();

}
