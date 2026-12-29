package com.stagepost.server.delivery;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import com.stagepost.api.ErrorCode;
import com.stagepost.api.event.Acknowledgement;
import com.stagepost.api.event.DeliveryOutcome;
import com.stagepost.api.instance.InstanceAnswer;
import com.stagepost.core.audit.AuditEvent;
import com.stagepost.core.instance.InstanceRepository;
import com.stagepost.core.instance.InstanceStatus;
import com.stagepost.core.instance.WorkflowInstance;
import com.stagepost.server.audit.AuditActor;
import com.stagepost.server.audit.AuditDetails;
import com.stagepost.server.audit.AuditWriter;
import com.stagepost.server.error.RequestRefusedException;
import com.stagepost.server.instance.InstanceForCaller;
import com.stagepost.server.instance.InstanceOpener;
import com.stagepost.server.instance.OpenedInstance;
import com.stagepost.server.outbox.OutboxWriter;
import com.stagepost.server.security.AccessRules;
import com.stagepost.server.security.Caller;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Changes the status of a finished instance: after an acknowledgement, after none came in time, and
 * when a person retries or closes a failed delivery.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Service
public class DeliveryService {

	private static final int BATCH = 100;

	private static final Pattern ERROR_CODE = Pattern.compile("[A-Z0-9_]{1,64}");

	private final InstanceOpener opener;

	private final InstanceRepository instances;

	private final AuditWriter audit;

	private final OutboxWriter outbox;

	private final AccessRules access;

	private final DeliverySettings settings;

	DeliveryService(InstanceOpener opener, InstanceRepository instances, AuditWriter audit, OutboxWriter outbox,
			AccessRules access, DeliverySettings settings) {
		this.opener = opener;
		this.instances = instances;
		this.audit = audit;
		this.outbox = outbox;
		this.access = access;
		this.settings = settings;
	}

	/**
	 * Does nothing if the acknowledgement is late, repeated, or about another team's instance.
	 * @param clientKey whose topic it came from
	 */
	@Transactional
	public void acknowledge(String clientKey, Acknowledgement acknowledgement) {
		Optional<OpenedInstance> found = opener.lock(acknowledgement.instanceId())
			.filter(opened -> opened.client().clientKey().equals(clientKey));
		if (found.isEmpty()) {
			return;
		}
		WorkflowInstance instance = found.get().instance();
		boolean waiting = instance.status() == InstanceStatus.DELIVERING;
		if (!waiting && instance.status() != InstanceStatus.DELIVERY_FAILED) {
			return;
		}
		AuditActor actor = AuditActor.client(clientKey);
		switch (acknowledgement.outcome()) {
			case SAVED -> change(instance, InstanceStatus.DELIVERED, null, AuditEvent.DELIVERED, actor);
			case CONFLICT -> change(instance, InstanceStatus.CONFLICT, null, AuditEvent.CONFLICT, actor);
			case FAILED -> {
				String errorCode = errorCode(acknowledgement);
				if (acknowledgement.attempt() != instance.attempt()) {
					return;
				}
				if (waiting) {
					change(instance, InstanceStatus.DELIVERY_FAILED, errorCode, AuditEvent.DELIVERY_FAILED, actor);
				}
				else if (!errorCode.equals(instance.errorCode())) {
					// After NO_ACK this proves that nothing was saved, so closing becomes possible
					instances.changeErrorCode(instance.id(), errorCode);
					write(instance, errorCode, AuditEvent.DELIVERY_FAILED, actor);
				}
			}
		}
	}

	/** Returns whether there may be more. */
	@Transactional
	public boolean failWithoutAcknowledgement() {
		List<WorkflowInstance> late = instances
			.lockWithoutAcknowledgement(Instant.now().minus(settings.ackTimeout()), BATCH);
		late.forEach(instance -> change(instance, InstanceStatus.DELIVERY_FAILED, InstanceForCaller.NO_ACK,
				AuditEvent.DELIVERY_FAILED, AuditActor.SYSTEM));
		return late.size() == BATCH;
	}

	/** Sends the same record again. */
	@Transactional
	public InstanceAnswer retry(Caller caller, UUID id) {
		OpenedInstance opened = lockFailed(caller, id);
		int attempt = instances.startDelivery(opened.instance());
		outbox.deliver(opened.client(), opened.instance(), attempt, opened.definition().workflow(),
				opened.current().state(), opened.data());
		audit.write(id, AuditActor.person(caller.id()), AuditEvent.RETRIED, AuditDetails.of("attempt", attempt));
		return answer(opened, InstanceStatus.DELIVERING);
	}

	/** Gives up on the delivery, which frees the record key. */
	@Transactional
	public InstanceAnswer close(Caller caller, UUID id) {
		OpenedInstance opened = lockFailed(caller, id);
		if (InstanceForCaller.NO_ACK.equals(opened.instance().errorCode())) {
			throw new RequestRefusedException(ErrorCode.INVALID_STATUS,
					"The record may already be saved, because no answer came. Retry instead");
		}
		instances.changeStatus(opened.instance(), InstanceStatus.CANCELLED, opened.instance().errorCode());
		outbox.ended(opened.client(), opened.instance(), opened.definition().workflow(), InstanceStatus.CANCELLED,
				opened.current().state());
		audit.write(id, AuditActor.person(caller.id()), AuditEvent.CLOSED_BY_PERSON,
				AuditDetails.of("attempt", opened.instance().attempt(), "errorCode", opened.instance().errorCode()));
		return answer(opened, InstanceStatus.CANCELLED);
	}

	private OpenedInstance lockFailed(Caller caller, UUID id) {
		OpenedInstance opened = opener.lock(id, caller);
		access.requirePerson(caller);
		if (!access.mayHandleFailure(caller, opened.instance(), opened.definition())) {
			throw new RequestRefusedException(ErrorCode.NOT_ALLOWED_HERE, "Someone other than the starter must do this");
		}
		if (opened.instance().status() != InstanceStatus.DELIVERY_FAILED) {
			throw new RequestRefusedException(ErrorCode.INVALID_STATUS,
					"Not possible while the status is " + opened.instance().status());
		}
		return opened;
	}

	private void change(WorkflowInstance instance, InstanceStatus next, String errorCode, AuditEvent event,
			AuditActor actor) {
		instances.changeStatus(instance, next, errorCode);
		write(instance, errorCode, event, actor);
	}

	private void write(WorkflowInstance instance, String errorCode, AuditEvent event, AuditActor actor) {
		audit.write(instance.id(), actor, event,
				AuditDetails.of("attempt", instance.attempt(), "errorCode", errorCode));
	}

	/** A team must not send a message with customer data in it, and cannot use StagePost's own code. */
	private static String errorCode(Acknowledgement acknowledgement) {
		String code = acknowledgement.errorCode();
		return (code != null && ERROR_CODE.matcher(code).matches() && !code.equals(InstanceForCaller.NO_ACK)) ? code
				: "UNKNOWN";
	}

	private static InstanceAnswer answer(OpenedInstance opened, InstanceStatus status) {
		return new InstanceAnswer(opened.instance().id(), status.name(), opened.current().state(),
				opened.current().visit(), opened.instance().revision());
	}

}
