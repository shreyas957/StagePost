package com.stagepost.core.audit;

/**
 * Who caused an audit entry.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public enum AuditActorType {

	PERSON,

	/** Reserved for software agents. Nothing writes it yet. */
	AGENT,

	/** A calling service. */
	CLIENT,

	/** StagePost itself, for example when no acknowledgement came. */
	SYSTEM

}
