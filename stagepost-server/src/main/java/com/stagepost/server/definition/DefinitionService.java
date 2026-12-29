package com.stagepost.server.definition;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.stagepost.api.ErrorCode;
import com.stagepost.api.workflow.WorkflowProblem;
import com.stagepost.core.client.ClientService;
import com.stagepost.core.client.ClientServiceRepository;
import com.stagepost.core.workflow.VersionStatus;
import com.stagepost.core.workflow.VersionWarning;
import com.stagepost.core.workflow.WorkflowVersion;
import com.stagepost.core.workflow.WorkflowVersionRepository;
import com.stagepost.engine.checker.CheckResult;
import com.stagepost.engine.checker.WorkflowChecker;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.reader.InvalidWorkflowException;
import com.stagepost.engine.reader.WorkflowReader;
import com.stagepost.server.error.RequestRefusedException;
import com.stagepost.server.security.AccessRules;
import com.stagepost.server.security.Caller;
import com.stagepost.server.sql.Texts;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Uploading and publishing workflow files. An owner uploads, and an admin who is someone else
 * publishes.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Service
public class DefinitionService {

	private final ClientServiceRepository clients;

	private final WorkflowVersionRepository versions;

	private final WorkflowReader reader;

	private final WorkflowChecker checker;

	private final AccessRules access;

	DefinitionService(ClientServiceRepository clients, WorkflowVersionRepository versions, WorkflowReader reader,
			WorkflowChecker checker, AccessRules access) {
		this.clients = clients;
		this.versions = versions;
		this.reader = reader;
		this.checker = checker;
		this.access = access;
	}

	/** Checks a file and saves it as a draft under the next version number. */
	@Transactional
	public WorkflowVersion upload(Caller caller, String clientKey, String workflowKey, String yaml) {
		ClientService client = clients.findByClientKey(clientKey)
			.filter(found -> access.isOwner(caller, found))
			.orElseThrow(() -> new RequestRefusedException(ErrorCode.NOT_PERMITTED,
					"Only the owner of this application's workflows can upload one"));
		List<VersionWarning> warnings = check(yaml, workflowKey);
		clients.lock(client.id());
		return versions.insertDraft(client.id(), workflowKey, yaml, warnings, caller.id());
	}

	/** @param warningsReason why the warnings are accepted; needed only if there are any */
	@Transactional
	public WorkflowVersion publish(Caller caller, String clientKey, String workflowKey, int number,
			String warningsReason) {
		access.requireAdmin(caller);
		ClientService client = clients.findByClientKey(clientKey).orElseThrow(RequestRefusedException::notFound);
		clients.lock(client.id());
		WorkflowVersion version = versions.find(client.id(), workflowKey, number)
			.orElseThrow(RequestRefusedException::notFound);
		if (version.draftedBy().equals(caller.id())) {
			throw new RequestRefusedException(ErrorCode.NOT_PERMITTED, "Someone else must publish your draft");
		}
		if (version.status() != VersionStatus.DRAFT) {
			throw new RequestRefusedException(ErrorCode.INVALID_STATUS, "This version is already " + version.status());
		}
		Optional<WorkflowVersion> published = versions.findPublished(client.id(), workflowKey);
		if (published.isPresent() && published.get().version() > number) {
			throw new RequestRefusedException(ErrorCode.INVALID_STATUS,
					"A newer version is already published. Upload this file again");
		}
		// The checks can have become stricter since the upload
		List<VersionWarning> warnings = check(version.yaml(), workflowKey);
		String reason = StringUtils.hasText(warningsReason) ? warningsReason.strip() : null;
		if (!warnings.isEmpty() && reason == null) {
			throw new RequestRefusedException(ErrorCode.WARNINGS_NOT_ACCEPTED,
					"This version has warnings. Publish it with a reason", Map.of("problems", problems(warnings)));
		}
		if (reason != null && (reason.length() > 2000 || !Texts.canBeStored(reason))) {
			throw new RequestRefusedException(ErrorCode.INVALID_DATA, "The reason can have at most 2000 characters, and only ones that can be stored");
		}
		versions.retirePublished(client.id(), workflowKey);
		versions.publish(version.id(), caller.id(), warnings, warnings.isEmpty() ? null : reason);
		return versions.find(version.id()).orElseThrow();
	}

	/** The clients whose workflows this person may see: all for an admin, otherwise the ones they own. */
	@Transactional(readOnly = true)
	public List<ClientService> clients(Caller caller) {
		boolean admin = access.isAdmin(caller);
		return clients.findAll().stream().filter(client -> admin || access.isOwner(caller, client)).toList();
	}

	/** Whether this person is an admin or owns the workflows of some client. */
	@Transactional(readOnly = true)
	public boolean mayManage(Caller caller) {
		return access.isAdmin(caller) || !clients(caller).isEmpty();
	}

	@Transactional(readOnly = true)
	public void requireManager(Caller caller) {
		if (!mayManage(caller)) {
			throw new RequestRefusedException(ErrorCode.NOT_PERMITTED, "Only admins and workflow owners may see this");
		}
	}

	/** All versions of these clients' workflows, newest first. */
	@Transactional(readOnly = true)
	public List<WorkflowVersion> versions(List<ClientService> of) {
		return versions.findByClients(of.stream().map(ClientService::id).toList());
	}

	/** Returns the warnings, or refuses the file with all its problems. */
	private List<VersionWarning> check(String yaml, String workflowKey) {
		CheckResult result;
		try {
			WorkflowDefinition definition = reader.read(yaml);
			result = checker.check(definition, workflowKey);
			refuseAdminRole(definition, result.refusals());
		}
		catch (InvalidWorkflowException ex) {
			throw invalid(ex.problems());
		}
		if (!result.refusals().isEmpty()) {
			throw invalid(result.refusals());
		}
		return result.warnings().stream().map(found -> new VersionWarning(found.line(), found.message())).toList();
	}

	/** The checker does not know the admin role, because it is a setting of the server. */
	private void refuseAdminRole(WorkflowDefinition definition, List<com.stagepost.engine.definition.WorkflowProblem> others) {
		List<com.stagepost.engine.definition.WorkflowProblem> problems = new ArrayList<>(others);
		definition.states()
			.values()
			.stream()
			.filter(state -> access.isAdminRole(state.role()))
			.map(state -> new com.stagepost.engine.definition.WorkflowProblem(state.line(), "state " + state.name()
					+ ": " + state.role() + " is the role of admins, who never see record data"))
			.forEach(problems::add);
		if (problems.size() > others.size()) {
			problems.sort(Comparator.comparingInt(com.stagepost.engine.definition.WorkflowProblem::line));
			throw invalid(problems);
		}
	}

	private static RequestRefusedException invalid(
			List<com.stagepost.engine.definition.WorkflowProblem> problems) {
		return new RequestRefusedException(ErrorCode.INVALID_WORKFLOW, "The workflow file has problems",
				Map.of("problems",
						problems.stream().map(found -> new WorkflowProblem(found.line(), found.message())).toList()));
	}

	private static List<WorkflowProblem> problems(List<VersionWarning> warnings) {
		return warnings.stream().map(found -> new WorkflowProblem(found.line(), found.message())).toList();
	}

}
