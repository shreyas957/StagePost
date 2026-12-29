package com.stagepost.server.instance;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.stagepost.api.ErrorCode;
import com.stagepost.api.instance.InstanceAnswer;
import com.stagepost.api.instance.StartRequest;
import com.stagepost.core.ActorType;
import com.stagepost.core.audit.AuditEvent;
import com.stagepost.core.client.ClientService;
import com.stagepost.core.client.ClientServiceRepository;
import com.stagepost.core.instance.InstanceRepository;
import com.stagepost.core.instance.InstanceRevision;
import com.stagepost.core.instance.InstanceStatus;
import com.stagepost.core.instance.StateVisit;
import com.stagepost.core.instance.WorkflowInstance;
import com.stagepost.core.workflow.WorkflowVersion;
import com.stagepost.core.workflow.WorkflowVersionRepository;
import com.stagepost.engine.WorkflowEngine;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.move.MoveOutcome;
import com.stagepost.engine.move.Starter;
import com.stagepost.server.audit.AuditActor;
import com.stagepost.server.audit.AuditDetails;
import com.stagepost.server.audit.AuditWriter;
import com.stagepost.server.definition.DefinitionCache;
import com.stagepost.server.error.RequestRefusedException;
import com.stagepost.server.json.Json;
import com.stagepost.server.security.Caller;
import com.stagepost.server.security.CallerType;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Starts an instance for a calling service. The same request sent again gives the same instance.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Service
public class StartService {

	/** The open instance found by one query can have ended before the next. Then the start is tried again. */
	private static final int MAX_TRIES = 3;

	private final ClientServiceRepository clients;

	private final WorkflowVersionRepository versions;

	private final DefinitionCache definitions;

	private final WorkflowEngine engine;

	private final InstanceRepository instances;

	private final OutcomeSaver outcomes;

	private final AuditWriter audit;

	private final RecordCheck check;

	private final Json json;

	StartService(ClientServiceRepository clients, WorkflowVersionRepository versions, DefinitionCache definitions,
			WorkflowEngine engine, InstanceRepository instances, OutcomeSaver outcomes, AuditWriter audit,
			RecordCheck check, Json json) {
		this.clients = clients;
		this.versions = versions;
		this.definitions = definitions;
		this.engine = engine;
		this.instances = instances;
		this.outcomes = outcomes;
		this.audit = audit;
		this.check = check;
		this.json = json;
	}

	@Transactional
	public StartResult start(Caller caller, String idempotencyKey, StartRequest request) {
		ClientService client = client(caller);
		checkRequest(client, idempotencyKey, request);
		byte[] hash = json.hash(request);
		Optional<StartResult> repeated = repeated(client, idempotencyKey, hash);
		if (repeated.isPresent()) {
			return repeated.get();
		}
		WorkflowVersion version = versions.findPublished(client.id(), request.workflow())
			.orElseThrow(() -> new RequestRefusedException(ErrorCode.WORKFLOW_NOT_FOUND,
					"This application has no published workflow with that name"));
		WorkflowDefinition definition = definitions.get(version);
		Starter starter = new Starter(request.starterId(), ActorType.PERSON);
		MoveOutcome outcome = engine.start(definition, request.data(), request.previousData(), starter);

		for (int i = 0; i < MAX_TRIES; i++) {
			WorkflowInstance instance = newInstance(client, version, definition, request, idempotencyKey, hash);
			if (instances.insert(instance)) {
				return new StartResult(save(instance, client, definition, outcome, request), true);
			}
			// Another start was first, maybe a moment ago
			repeated = repeated(client, idempotencyKey, hash);
			if (repeated.isPresent()) {
				return repeated.get();
			}
			Optional<WorkflowInstance> open = instances.findOpen(client.id(), definition.recordType(),
					request.recordKey());
			if (open.isPresent()) {
				throw new RequestRefusedException(ErrorCode.OPEN_INSTANCE_EXISTS,
						"This record is already in a workflow", Map.of("instanceId", open.get().id()));
			}
		}
		throw new IllegalStateException("The record could not be started and has no open instance");
	}

	private ClientService client(Caller caller) {
		return Optional.of(caller)
			.filter(c -> c.type() == CallerType.CLIENT)
			.flatMap(c -> clients.findByOauthClientId(c.oauthClientId()))
			.orElseThrow(() -> new RequestRefusedException(ErrorCode.NOT_PERMITTED,
					"Only a registered application can start a workflow"));
	}

	private void checkRequest(ClientService client, String idempotencyKey, StartRequest request) {
		requireLength(StartRequest.IDEMPOTENCY_KEY_HEADER, idempotencyKey, 100);
		requireLength("workflow", request.workflow(), 200);
		requireLength("recordKey", request.recordKey(), 200);
		requireLength("starterId", request.starterId(), 200);
		if (request.data() == null) {
			throw new RequestRefusedException(ErrorCode.BAD_REQUEST, "data is missing");
		}
		check.values(request.data());
		check.size(request.data(), "data");
		if (request.previousData() != null) {
			check.values(request.previousData());
			check.size(request.previousData(), "previousData");
		}
		if (request.baseVersion() != null) {
			requireLength("baseVersion", request.baseVersion(), 200);
		}
		if (request.pageUrl() != null && !isAllowed(request.pageUrl(), client.pageUrlHost())) {
			throw new RequestRefusedException(ErrorCode.INVALID_DATA,
					"pageUrl must start with https and use the host registered for this application");
		}
	}

	private void requireLength(String name, String value, int max) {
		if (!StringUtils.hasText(value) || value.length() > max) {
			throw new RequestRefusedException(ErrorCode.BAD_REQUEST, name + " must have 1 to " + max + " characters");
		}
		check.text(value, name);
	}

	private static boolean isAllowed(String pageUrl, String host) {
		try {
			URI uri = new URI(pageUrl);
			// The authority also holds a user name and a port, so neither can be added
			return pageUrl.length() <= 2000 && "https".equalsIgnoreCase(uri.getScheme()) && host != null
					&& host.equalsIgnoreCase(uri.getRawAuthority());
		}
		catch (URISyntaxException ex) {
			return false;
		}
	}

	private Optional<StartResult> repeated(ClientService client, String idempotencyKey, byte[] hash) {
		return instances.findByIdempotencyKey(client.id(), idempotencyKey).map(existing -> {
			if (!Arrays.equals(existing.requestHash(), hash)) {
				throw new RequestRefusedException(ErrorCode.IDEMPOTENCY_KEY_REUSED,
						"This idempotency key was already used for another request");
			}
			List<StateVisit> visits = instances.findVisits(existing.id());
			StateVisit current = visits.getLast();
			return new StartResult(new InstanceAnswer(existing.id(), existing.status().name(), current.state(),
					current.visit(), existing.revision()), false);
		});
	}

	private static WorkflowInstance newInstance(ClientService client, WorkflowVersion version,
			WorkflowDefinition definition, StartRequest request, String idempotencyKey, byte[] hash) {
		return new WorkflowInstance(UUID.randomUUID(), client.id(), version.id(), definition.recordType(),
				request.recordKey(), definition.oneAtATime(), InstanceStatus.RUNNING, 1, 0, request.starterId(),
				ActorType.PERSON, null, request.baseVersion(), request.previousData(), idempotencyKey, hash,
				request.pageUrl(), null, null, null, null);
	}

	private InstanceAnswer save(WorkflowInstance instance, ClientService client, WorkflowDefinition definition,
			MoveOutcome outcome, StartRequest request) {
		AuditActor actor = AuditActor.client(client.clientKey());
		instances.insertRevision(new InstanceRevision(instance.id(), 1, request.data(), definition.start(),
				instance.starterId(), null));
		audit.write(instance.id(), actor, AuditEvent.STARTED,
				AuditDetails.of("starter", instance.starterId(), "revision", 1));
		return outcomes.save(instance, client, definition, outcome, request.data(), 1, actor);
	}

}
