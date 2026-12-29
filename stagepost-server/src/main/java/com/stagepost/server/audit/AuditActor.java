package com.stagepost.server.audit;

import com.stagepost.core.audit.AuditActorType;

/**
 * Who caused a change.
 *
 * <p>Created: 2026-12-29
 *
 * @param id a person's ID, a client key, or {@code stagepost}
 * @author Shreyas
 * @since 0.0.1
 */
public record AuditActor(String id, AuditActorType type) {

	/** StagePost itself. */
	public static final AuditActor SYSTEM = new AuditActor("stagepost", AuditActorType.SYSTEM);

	public static AuditActor person(String id) {
		return new AuditActor(id, AuditActorType.PERSON);
	}

	public static AuditActor client(String clientKey) {
		return new AuditActor(clientKey, AuditActorType.CLIENT);
	}

}
