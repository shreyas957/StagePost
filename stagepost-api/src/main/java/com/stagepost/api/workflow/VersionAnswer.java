package com.stagepost.api.workflow;

import java.util.List;

/**
 * Answer to uploading and to publishing a workflow.
 *
 * <p>Created: 2026-12-29
 *
 * @param workflow name of the workflow
 * @param version version number, given at upload
 * @param status {@code DRAFT}, {@code PUBLISHED} or {@code RETIRED}
 * @param warnings what an admin must accept with a reason before publishing
 * @author Shreyas
 * @since 0.0.1
 */
public record VersionAnswer(String workflow, int version, String status, List<WorkflowProblem> warnings) {
}
