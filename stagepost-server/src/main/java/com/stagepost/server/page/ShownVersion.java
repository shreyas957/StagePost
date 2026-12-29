package com.stagepost.server.page;

import java.util.List;

import com.stagepost.core.workflow.VersionWarning;
import com.stagepost.core.workflow.WorkflowVersion;

/**
 * One version of a workflow, as shown on a page.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
record ShownVersion(String workflow, int number, String status, List<VersionWarning> warnings, String warningsReason,
		String draftedBy, String drafted, String publishedBy, String published) {

	static ShownVersion of(WorkflowVersion version, String personId) {
		return new ShownVersion(version.workflowKey(), version.version(), version.status().name(), version.warnings(),
				version.warningsReason(), ListedRecord.person(version.draftedBy(), personId),
				Shown.time(version.draftedAt()),
				(version.publishedBy() != null) ? ListedRecord.person(version.publishedBy(), personId) : null,
				Shown.time(version.publishedAt()));
	}

}
