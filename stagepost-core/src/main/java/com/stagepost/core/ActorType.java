package com.stagepost.core;

/**
 * Who starts an instance or acts on it. Always {@link #PERSON} in version 1.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public enum ActorType {

	PERSON,

	/** Reserved for software agents. Nothing writes it yet. */
	AGENT

}
