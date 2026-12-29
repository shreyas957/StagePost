package com.stagepost.core.audit;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Stores audit entries. There is no way to change or delete one.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public interface AuditRepository {

	void insert(AuditEntry entry);

	Optional<AuditEntry> findLast(UUID instanceId);

	/** Oldest first. */
	List<AuditEntry> findAll(UUID instanceId);

}
