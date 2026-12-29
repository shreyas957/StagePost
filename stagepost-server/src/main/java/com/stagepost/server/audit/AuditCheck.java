package com.stagepost.server.audit;

import java.util.Arrays;
import java.util.OptionalLong;
import java.util.UUID;

import com.stagepost.core.audit.AuditEntry;
import com.stagepost.core.audit.AuditRepository;

import org.springframework.stereotype.Component;

/**
 * Walks an instance's audit chain and finds an entry that was changed afterwards. It cannot see that
 * the last entries were deleted, or that someone wrote the whole chain again.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component
public class AuditCheck {

	private final AuditRepository entries;

	private final AuditHash hash;

	AuditCheck(AuditRepository entries, AuditHash hash) {
		this.entries = entries;
		this.hash = hash;
	}

	/** The number of the first entry that does not fit, or empty if the chain is whole. */
	public OptionalLong firstBroken(UUID instanceId) {
		long expected = 1;
		byte[] previous = null;
		for (AuditEntry entry : entries.findAll(instanceId)) {
			if (entry.seq() != expected || !Arrays.equals(entry.prevHash(), previous)
					|| !Arrays.equals(entry.hash(), hash.of(entry))) {
				return OptionalLong.of(expected);
			}
			previous = entry.hash();
			expected++;
		}
		return OptionalLong.empty();
	}

}
