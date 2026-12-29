package com.stagepost.core.workflow;

import java.util.List;
import java.util.Optional;

/**
 * Stores the versions of all workflows.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public interface WorkflowVersionRepository {

	/**
	 * Saves a draft under the next free version number. The client's row must be locked.
	 */
	WorkflowVersion insertDraft(long clientServiceId, String workflowKey, String yaml, List<VersionWarning> warnings,
			String draftedBy);

	Optional<WorkflowVersion> find(long id);

	Optional<WorkflowVersion> find(long clientServiceId, String workflowKey, int version);

	Optional<WorkflowVersion> findPublished(long clientServiceId, String workflowKey);

	/** All versions of these clients, by workflow name and newest first. */
	List<WorkflowVersion> findByClients(List<Long> clientServiceIds);

	/** Must come before {@link #publish}, because only one version can be published at a time. */
	void retirePublished(long clientServiceId, String workflowKey);

	void publish(long id, String publishedBy, List<VersionWarning> warnings, String warningsReason);

}
