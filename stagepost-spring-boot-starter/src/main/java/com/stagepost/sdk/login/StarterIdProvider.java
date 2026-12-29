package com.stagepost.sdk.login;

/**
 * Tells who is starting a workflow. The default reads the current OpenID Connect login.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@FunctionalInterface
public interface StarterIdProvider {

	/** The person's ID as StagePost sees it when they sign in there, or null if no person is signed in. */
	String currentStarterId();

}
