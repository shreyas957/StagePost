package com.stagepost.server.instance;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.stagepost.core.client.ClientService;
import com.stagepost.core.client.ClientServiceRepository;
import com.stagepost.core.instance.InstanceRepository;
import com.stagepost.core.instance.InstanceRevision;
import com.stagepost.core.instance.WorkflowInstance;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.server.definition.DefinitionCache;
import com.stagepost.server.error.RequestRefusedException;
import com.stagepost.server.security.AccessRules;
import com.stagepost.server.security.Caller;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads an instance for a caller. One the caller may not see gives the same answer as an unknown ID.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component
public class InstanceOpener {

	private final InstanceRepository instances;

	private final ClientServiceRepository clients;

	private final DefinitionCache definitions;

	private final AccessRules access;

	InstanceOpener(InstanceRepository instances, ClientServiceRepository clients, DefinitionCache definitions,
			AccessRules access) {
		this.instances = instances;
		this.clients = clients;
		this.definitions = definitions;
		this.access = access;
	}

	@Transactional(readOnly = true)
	public OpenedInstance read(UUID id, Caller caller) {
		return open(instances.find(id).orElseThrow(RequestRefusedException::notFound), caller);
	}

	/** Locks the instance until the transaction ends, so that everything read here stays true. */
	@Transactional(propagation = Propagation.MANDATORY)
	public OpenedInstance lock(UUID id, Caller caller) {
		return open(instances.lock(id).orElseThrow(RequestRefusedException::notFound), caller);
	}

	/** For changes that StagePost makes itself. Nobody's rights are checked. */
	@Transactional(propagation = Propagation.MANDATORY)
	public Optional<OpenedInstance> lock(UUID id) {
		return instances.lock(id).map(this::open);
	}

	private OpenedInstance open(WorkflowInstance instance, Caller caller) {
		OpenedInstance opened = open(instance);
		if (!access.mayRead(caller, instance, opened.definition(), opened.client())) {
			throw RequestRefusedException.notFound();
		}
		return opened;
	}

	private OpenedInstance open(WorkflowInstance instance) {
		ClientService client = clients.find(instance.clientServiceId()).orElseThrow();
		WorkflowDefinition definition = definitions.get(instance.workflowVersionId());
		Map<String, Object> data = instances.findRevision(instance.id(), instance.revision())
			.map(InstanceRevision::data)
			.orElseThrow();
		return new OpenedInstance(instance, client, definition, data, instances.findVisits(instance.id()),
				instances.findActions(instance.id()));
	}

}
