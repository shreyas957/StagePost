package com.stagepost.server.audit;

import java.io.ByteArrayOutputStream;
import java.util.List;

import com.stagepost.core.audit.AuditEntry;
import com.stagepost.server.json.Json;

import org.springframework.stereotype.Component;

/**
 * Calculates the hash that ties an audit entry to the one before it.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component
class AuditHash {

	private final Json json;

	AuditHash(Json json) {
		this.json = json;
	}

	/** Ignores the entry's own {@code hash}. */
	byte[] of(AuditEntry entry) {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		if (entry.prevHash() != null) {
			bytes.writeBytes(entry.prevHash());
		}
		bytes.writeBytes(Json.utf8(json.write(List.of(entry.instanceId().toString(), entry.seq(), entry.at().toString(),
				entry.actor(), entry.actorType().name(), entry.event().name(), entry.details()))));
		return Json.sha256(bytes.toByteArray());
	}

}
