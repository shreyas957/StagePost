package com.stagepost.core.workflow;

/**
 * Status of a workflow version.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public enum VersionStatus {

	DRAFT, PUBLISHED,

	/** Replaced by a newer version. Instances that started on it still follow it. */
	RETIRED

}
