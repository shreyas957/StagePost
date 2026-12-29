package com.stagepost.server.instance;

import java.util.List;
import java.util.Map;

import com.stagepost.api.instance.InstanceAnswer;
import com.stagepost.core.audit.AuditEvent;
import com.stagepost.core.client.ClientService;
import com.stagepost.core.instance.InstanceRepository;
import com.stagepost.core.instance.InstanceStatus;
import com.stagepost.core.instance.WorkflowInstance;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.move.EnteredVisit;
import com.stagepost.engine.move.MoveOutcome;
import com.stagepost.server.audit.AuditActor;
import com.stagepost.server.audit.AuditDetails;
import com.stagepost.server.audit.AuditWriter;
import com.stagepost.server.outbox.OutboxWriter;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saves the states a record entered, and what follows from them: status, audit entries and events.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component
class OutcomeSaver {

	private final InstanceRepository instances;

	private final AuditWriter audit;

	private final OutboxWriter outbox;

	OutcomeSaver(InstanceRepository instances, AuditWriter audit, OutboxWriter outbox) {
		this.instances = instances;
		this.audit = audit;
		this.outbox = outbox;
	}

	/**
	 * @param data the record after the move
	 * @param revision its number
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	InstanceAnswer save(WorkflowInstance instance, ClientService client, WorkflowDefinition definition,
			MoveOutcome outcome, Map<String, Object> data, int revision, AuditActor actor) {
		enter(instance, client, definition, outcome.entered(), actor);
		InstanceStatus status = instance.status();
		if (outcome.deliver()) {
			status = InstanceStatus.DELIVERING;
			int attempt = instances.startDelivery(instance);
			outbox.deliver(client, instance, attempt, definition.workflow(), outcome.state(), data);
			audit.write(instance.id(), actor, AuditEvent.DELIVERY_REQUESTED, Map.of("attempt", attempt));
		}
		else if (outcome.ended()) {
			status = InstanceStatus.CLOSED;
			instances.changeStatus(instance, status, null);
			outbox.ended(client, instance, definition.workflow(), status, outcome.state());
		}
		return new InstanceAnswer(instance.id(), status.name(), outcome.state(), outcome.visit(), revision);
	}

	private void enter(WorkflowInstance instance, ClientService client, WorkflowDefinition definition,
			List<EnteredVisit> entered, AuditActor actor) {
		for (EnteredVisit visit : entered) {
			instances.enter(instance.id(), visit.visit(), visit.state());
			audit.write(instance.id(), actor, AuditEvent.MOVED, AuditDetails.of("visit", visit.visit(), "state", visit.state()));
			if (definition.state(visit.state()).notifyTeam()) {
				outbox.stateEntered(client, instance, definition.workflow(), visit.state(), visit.visit());
			}
		}
	}

}
