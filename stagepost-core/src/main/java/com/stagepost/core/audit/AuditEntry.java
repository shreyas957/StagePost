package com.stagepost.core.audit;

import java.time.Instant;
import java.util.UUID;

/**
 * One row of an instance's audit chain.
 *
 * <p>Created: 2026-12-29
 *
 * @param seq starts at 1, without gaps
 * @param at cut to microseconds, which is what PostgreSQL can store
 * @param details JSON with names and numbers only, never record data or comments
 * @param prevHash the hash of the row before, or null for the first
 * @author Shreyas
 * @since 0.0.1
 */
public record AuditEntry(UUID instanceId, long seq, Instant at, String actor, AuditActorType actorType,
		AuditEvent event, String details, byte[] prevHash, byte[] hash) {
}
