package com.stagepost.server.audit;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.stagepost.core.audit.AuditEntry;
import com.stagepost.core.audit.AuditEvent;
import com.stagepost.core.audit.AuditRepository;
import com.stagepost.server.json.Json;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adds an entry to an instance's audit chain, in the transaction of the change itself.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component
public class AuditWriter {

	private final AuditRepository entries;

	private final AuditHash hash;

	private final Json json;

	AuditWriter(AuditRepository entries, AuditHash hash, Json json) {
		this.entries = entries;
		this.hash = hash;
		this.json = json;
	}

	/**
	 * The instance must be new or locked, so that two entries cannot get the same number.
	 * @param details names and numbers only, never record data or comments
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void write(UUID instanceId, AuditActor actor, AuditEvent event, Map<String, Object> details) {
		Optional<AuditEntry> last = entries.findLast(instanceId);
		// PostgreSQL cannot store nanoseconds, and the hash must still fit after reading
		Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
		AuditEntry entry = new AuditEntry(instanceId, last.map(AuditEntry::seq).orElse(0L) + 1, at, actor.id(),
				actor.type(), event, json.write(details), last.map(AuditEntry::hash).orElse(null), null);
		entries.insert(new AuditEntry(entry.instanceId(), entry.seq(), entry.at(), entry.actor(), entry.actorType(),
				entry.event(), entry.details(), entry.prevHash(), hash.of(entry)));
	}

}
