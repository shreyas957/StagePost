package com.stagepost.server.security;

/**
 * What kind of caller sent a request.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public enum CallerType {

	/** A person acting with their own login. */
	PERSON,

	/** Another team's application. It can start workflows but never act in one. */
	CLIENT

}
