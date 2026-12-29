package com.stagepost.server.outbox;

import java.util.Map;
import java.util.UUID;

import com.stagepost.api.event.DeliverEvent;
import com.stagepost.api.event.EndedEvent;
import com.stagepost.api.event.StateEnteredEvent;
import com.stagepost.api.event.Topics;
import com.stagepost.api.event.WorkflowEvent;
import com.stagepost.core.client.ClientService;
import com.stagepost.core.instance.InstanceStatus;
import com.stagepost.core.instance.WorkflowInstance;
import com.stagepost.core.outbox.OutboxRepository;
import com.stagepost.server.json.Json;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adds events to the outbox, in the transaction of the change that causes them.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class OutboxWriter {

	private final OutboxRepository outbox;

	private final Json json;

	OutboxWriter(OutboxRepository outbox, Json json) {
		this.outbox = outbox;
		this.json = json;
	}

	public void deliver(ClientService client, WorkflowInstance instance, int attempt, String workflow, String endState,
			Map<String, Object> data) {
		write(client, new DeliverEvent(UUID.randomUUID(), instance.id(), attempt, workflow, endState,
				instance.recordKey(), instance.baseVersion(), data), attempt);
	}

	/** @param endState null if the instance was stopped before it reached one */
	public void ended(ClientService client, WorkflowInstance instance, String workflow, InstanceStatus status,
			String endState) {
		write(client, new EndedEvent(UUID.randomUUID(), instance.id(), workflow, status.name(), endState,
				instance.recordKey()), null);
	}

	public void stateEntered(ClientService client, WorkflowInstance instance, String workflow, String state,
			int visit) {
		write(client, new StateEnteredEvent(UUID.randomUUID(), instance.id(), workflow, state, visit,
				instance.recordKey()), null);
	}

	private void write(ClientService client, WorkflowEvent event, Integer attempt) {
		outbox.insert(event.eventId(), event.instanceId(), Topics.events(client.clientKey()), attempt,
				json.write(event));
	}

}
