package com.stagepost.server.instance;

import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

import com.stagepost.api.ErrorCode;
import com.stagepost.api.instance.ActionRequest;
import com.stagepost.api.instance.InstanceAnswer;
import com.stagepost.core.ActorType;
import com.stagepost.core.audit.AuditEvent;
import com.stagepost.core.instance.InstanceRepository;
import com.stagepost.core.instance.InstanceRevision;
import com.stagepost.core.instance.InstanceStatus;
import com.stagepost.core.instance.StateAction;
import com.stagepost.core.instance.StateVisit;
import com.stagepost.core.instance.WorkflowInstance;
import com.stagepost.engine.WorkflowEngine;
import com.stagepost.engine.move.Fields;
import com.stagepost.engine.move.MoveOutcome;
import com.stagepost.server.audit.AuditActor;
import com.stagepost.server.audit.AuditDetails;
import com.stagepost.server.audit.AuditWriter;
import com.stagepost.server.error.RequestRefusedException;
import com.stagepost.server.outbox.OutboxWriter;
import com.stagepost.server.security.AccessRules;
import com.stagepost.server.security.Caller;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Lets a person act on a running instance or cancel it. Everything happens in one transaction with the
 * instance locked, so a refusal leaves nothing behind.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Service
public class MoveService {

	private static final int MAX_COMMENT = 2000;

	private final InstanceOpener opener;

	private final AccessRules access;

	private final WorkflowEngine engine;

	private final InstanceRepository instances;

	private final OutcomeSaver outcomes;

	private final AuditWriter audit;

	private final OutboxWriter outbox;

	private final RecordCheck check;

	MoveService(InstanceOpener opener, AccessRules access, WorkflowEngine engine, InstanceRepository instances,
			OutcomeSaver outcomes, AuditWriter audit, OutboxWriter outbox, RecordCheck check) {
		this.opener = opener;
		this.access = access;
		this.engine = engine;
		this.instances = instances;
		this.outcomes = outcomes;
		this.audit = audit;
		this.outbox = outbox;
		this.check = check;
	}

	@Transactional
	public InstanceAnswer act(Caller caller, UUID id, ActionRequest request) {
		if (request.visit() == null || request.action() == null) {
			throw new RequestRefusedException(ErrorCode.BAD_REQUEST, "visit and action are needed");
		}
		OpenedInstance opened = opener.lock(id, caller);
		access.requirePerson(caller);
		requireRunning(opened.instance());
		Map<String, Object> changes = (request.changes() != null) ? request.changes() : Map.of();
		if (request.visit() == opened.current().visit()) {
			// Before the engine, because calculating with a huge number could use up the memory
			check.values(changes);
		}
		MoveOutcome outcome = engine.act(opened.definition(), opened.view(),
				new com.stagepost.engine.move.ActionRequest(caller.id(), caller.roles(), request.visit(),
						request.action(), changes, request.comment()));
		String comment = StringUtils.hasText(request.comment()) ? request.comment() : null;
		checkComment(comment);

		Map<String, Object> data = opened.data();
		int revision = opened.instance().revision();
		List<String> changed = null;
		if (outcome.newData() != null) {
			data = outcome.newData();
			check.size(data, "The record");
			revision++;
			changed = changedFields(opened.data(), data);
			instances.insertRevision(
					new InstanceRevision(id, revision, data, opened.current().state(), caller.id(), null));
		}
		instances.insertAction(new StateAction(null, id, opened.current().visit(), caller.id(), ActorType.PERSON, null,
				request.action(), comment, revision, null));
		AuditActor actor = AuditActor.person(caller.id());
		audit.write(id, actor, AuditEvent.ACTED, AuditDetails.of("visit", opened.current().visit(), "state",
				opened.current().state(), "action", request.action(), "revision", revision, "changed", changed));
		return outcomes.save(opened.instance(), opened.client(), opened.definition(), outcome, data, revision, actor);
	}

	/** Only the starter can cancel, and only while the instance is running. */
	@Transactional
	public InstanceAnswer cancel(Caller caller, UUID id) {
		OpenedInstance opened = opener.lock(id, caller);
		WorkflowInstance instance = opened.instance();
		if (!access.isStarter(caller, instance)) {
			throw new RequestRefusedException(ErrorCode.NOT_PERMITTED, "Only the person who started it can cancel it");
		}
		requireRunning(instance);
		instances.changeStatus(instance, InstanceStatus.CANCELLED, null);
		outbox.ended(opened.client(), instance, opened.definition().workflow(), InstanceStatus.CANCELLED, null);
		StateVisit current = opened.current();
		audit.write(id, AuditActor.person(caller.id()), AuditEvent.CANCELLED,
				AuditDetails.of("visit", current.visit(), "state", current.state()));
		return new InstanceAnswer(id, InstanceStatus.CANCELLED.name(), current.state(), current.visit(),
				instance.revision());
	}

	private static void requireRunning(WorkflowInstance instance) {
		if (instance.status() != InstanceStatus.RUNNING) {
			throw new RequestRefusedException(ErrorCode.INVALID_STATUS,
					"Not possible while the status is " + instance.status());
		}
	}

	private void checkComment(String comment) {
		if (comment != null && comment.length() > MAX_COMMENT) {
			throw new RequestRefusedException(ErrorCode.INVALID_DATA,
					"A comment can have at most " + MAX_COMMENT + " characters");
		}
		check.text(comment, "The comment");
	}

	private static List<String> changedFields(Map<String, Object> before, Map<String, Object> after) {
		return new TreeSet<>(after.keySet()).stream()
			.filter(name -> !Fields.same(before.get(name), after.get(name)))
			.toList();
	}

}
