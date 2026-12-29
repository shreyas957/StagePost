package com.stagepost.server.instance;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.stagepost.core.client.ClientService;
import com.stagepost.core.client.ClientServiceRepository;
import com.stagepost.core.instance.InboxPlace;
import com.stagepost.core.instance.InstanceRepository;
import com.stagepost.core.instance.InstanceRow;
import com.stagepost.core.instance.InstanceStatus;
import com.stagepost.engine.WorkflowEngine;
import com.stagepost.engine.definition.StateDefinition;
import com.stagepost.engine.definition.StateType;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.move.OfferedAction;
import com.stagepost.server.definition.DefinitionCache;
import com.stagepost.server.security.AccessRules;
import com.stagepost.server.security.Caller;
import com.stagepost.server.security.CallerType;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Answers what a caller may see: one instance, its history, and the lists. Each answer shows one moment,
 * although it needs several queries. Otherwise a person could get old data with the number of a new visit.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class InstanceQueryService {

	/** Longest list. There are no pages in v1. */
	public static final int LIMIT = 200;

	private final InstanceOpener opener;

	private final AccessRules access;

	private final WorkflowEngine engine;

	private final InstanceRepository instances;

	private final ClientServiceRepository clients;

	private final DefinitionCache definitions;

	InstanceQueryService(InstanceOpener opener, AccessRules access, WorkflowEngine engine,
			InstanceRepository instances, ClientServiceRepository clients, DefinitionCache definitions) {
		this.opener = opener;
		this.access = access;
		this.engine = engine;
		this.instances = instances;
		this.clients = clients;
		this.definitions = definitions;
	}

	/** One instance, with what this caller can do now. */
	public InstanceForCaller get(Caller caller, UUID id) {
		OpenedInstance opened = opener.read(id, caller);
		InstanceStatus status = opened.instance().status();
		List<OfferedAction> actions = (status == InstanceStatus.RUNNING && caller.type() == CallerType.PERSON)
				? engine.offer(opened.definition(), opened.view(), caller.id(), caller.roles()) : List.of();
		List<String> editable = actions.isEmpty() ? List.of()
				: opened.definition().state(opened.current().state()).edit();
		boolean failed = status == InstanceStatus.DELIVERY_FAILED
				&& access.mayHandleFailure(caller, opened.instance(), opened.definition());
		return new InstanceForCaller(opened, actions, editable,
				status == InstanceStatus.RUNNING && access.isStarter(caller, opened.instance()), failed,
				failed && !InstanceForCaller.NO_ACK.equals(opened.instance().errorCode()));
	}

	/** One instance with every version of its data. */
	public InstanceWithRevisions history(Caller caller, UUID id) {
		OpenedInstance opened = opener.read(id, caller);
		return new InstanceWithRevisions(opened, instances.findRevisions(id));
	}

	/** Records this person can act on now, then failed deliveries they can retry. */
	public List<ListedInstance> inbox(Caller caller) {
		access.requirePerson(caller);
		List<InboxPlace> places = new ArrayList<>();
		List<Long> withRole = new ArrayList<>();
		for (long versionId : instances.findVersionsInUse()) {
			WorkflowDefinition definition = definitions.get(versionId);
			definition.states().values().forEach(state -> addPlace(places, caller, versionId, state));
			if (access.holdsRole(caller, definition)) {
				withRole.add(versionId);
			}
		}
		List<InstanceRow> rows = new ArrayList<>(instances.findWaiting(places, caller.id(), LIMIT));
		rows.addAll(instances.findFailedDeliveries(withRole, caller.id(), LIMIT));
		return listed(rows);
	}

	/** Records this person started. */
	public List<ListedInstance> startedBy(Caller caller) {
		access.requirePerson(caller);
		return listed(instances.findStartedBy(caller.id(), LIMIT));
	}

	/** For the status page: everything for an admin, and a workflow owner's own clients. Without record data. */
	public List<ListedInstance> overview(Caller caller) {
		boolean admin = access.isAdmin(caller);
		List<Long> visible = clients.findAll()
			.stream()
			.filter(client -> admin || access.isOwner(caller, client))
			.map(ClientService::id)
			.toList();
		return listed(instances.findByClients(visible, LIMIT));
	}

	private static void addPlace(List<InboxPlace> places, Caller caller, long versionId, StateDefinition state) {
		if (state.type() != StateType.TASK) {
			return;
		}
		boolean starterOnly = state.role().equals(WorkflowDefinition.STARTER);
		if (starterOnly || caller.roles().contains(state.role())) {
			places.add(new InboxPlace(versionId, state.name(), starterOnly,
					state.notBy().contains(WorkflowDefinition.STARTER),
					state.notBy().stream().filter(name -> !name.equals(WorkflowDefinition.STARTER)).toList()));
		}
	}

	private List<ListedInstance> listed(List<InstanceRow> rows) {
		return rows.stream()
			.map(row -> new ListedInstance(row, definitions.get(row.workflowVersionId()).workflow()))
			.toList();
	}

}
