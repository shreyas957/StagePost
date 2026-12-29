package com.stagepost.sdk.login;

import org.springframework.http.HttpHeaders;

/**
 * Adds the application's own login to each call to StagePost. The default signs in with OAuth2 client
 * credentials.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@FunctionalInterface
public interface ServiceLogin {

	void addTo(HttpHeaders headers);

	/** StagePost did not accept the login. Forget what was kept of it, so that the next call signs in anew. */
	default void refused() {
	}

}
