package com.stagepost.server.web;

import java.util.List;

import com.stagepost.api.workflow.PublishRequest;
import com.stagepost.api.workflow.VersionAnswer;
import com.stagepost.api.workflow.WorkflowProblem;
import com.stagepost.core.workflow.WorkflowVersion;
import com.stagepost.server.definition.DefinitionService;
import com.stagepost.server.security.CurrentCaller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Uploading and publishing workflows over REST.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@RestController
@RequestMapping("/api/v1/clients/{clientKey}/workflows/{workflowKey}")
class WorkflowController {

	private final DefinitionService definitions;

	private final CurrentCaller caller;

	WorkflowController(DefinitionService definitions, CurrentCaller caller) {
		this.definitions = definitions;
		this.caller = caller;
	}

	/** The body is the workflow file itself. */
	@PostMapping(path = "/drafts",
			consumes = { "application/yaml", "application/x-yaml", "text/yaml", "text/x-yaml", "text/plain" })
	@ResponseStatus(HttpStatus.CREATED)
	VersionAnswer upload(@PathVariable String clientKey, @PathVariable String workflowKey, @RequestBody String yaml) {
		return answer(definitions.upload(caller.get(), clientKey, workflowKey, yaml));
	}

	@PostMapping("/versions/{version}/publish")
	VersionAnswer publish(@PathVariable String clientKey, @PathVariable String workflowKey, @PathVariable int version,
			@RequestBody(required = false) PublishRequest request) {
		return answer(definitions.publish(caller.get(), clientKey, workflowKey, version,
				(request != null) ? request.warningsReason() : null));
	}

	private static VersionAnswer answer(WorkflowVersion version) {
		List<WorkflowProblem> warnings = version.warnings()
			.stream()
			.map(found -> new WorkflowProblem(found.line(), found.message()))
			.toList();
		return new VersionAnswer(version.workflowKey(), version.version(), version.status().name(), warnings);
	}

}
