package com.stagepost.core.workflow;

import java.time.Instant;
import java.util.List;

/**
 * One uploaded version of a workflow file. The YAML never changes.
 *
 * <p>Created: 2026-12-29
 *
 * @param id null until it is saved
 * @param warningsReason why the admin accepted the warnings, or null
 * @param publishedBy null for a draft
 * @author Shreyas
 * @since 0.0.1
 */
public record WorkflowVersion(Long id, long clientServiceId, String workflowKey, int version, VersionStatus status,
		String yaml, List<VersionWarning> warnings, String warningsReason, String draftedBy, Instant draftedAt,
		String publishedBy, Instant publishedAt) {

	public WorkflowVersion {
		warnings = List.copyOf(warnings);
	}

}
