package com.stagepost.server.definition;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.stagepost.core.workflow.WorkflowVersion;
import com.stagepost.core.workflow.WorkflowVersionRepository;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.reader.WorkflowReader;

import org.springframework.stereotype.Component;

/**
 * Workflow files after reading, by version ID. The file of a version never changes, so nothing expires.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component
public class DefinitionCache {

	private final Map<Long, WorkflowDefinition> definitions = new ConcurrentHashMap<>();

	private final WorkflowVersionRepository versions;

	private final WorkflowReader reader;

	DefinitionCache(WorkflowVersionRepository versions, WorkflowReader reader) {
		this.versions = versions;
		this.reader = reader;
	}

	public WorkflowDefinition get(long versionId) {
		WorkflowDefinition known = definitions.get(versionId);
		return (known != null) ? known : get(versions.find(versionId)
			.orElseThrow(() -> new IllegalStateException("No workflow version " + versionId)));
	}

	public WorkflowDefinition get(WorkflowVersion version) {
		return definitions.computeIfAbsent(version.id(), id -> reader.read(version.yaml()));
	}

}
