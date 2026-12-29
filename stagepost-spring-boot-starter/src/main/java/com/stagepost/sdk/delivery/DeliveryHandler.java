package com.stagepost.sdk.delivery;

import java.lang.reflect.UndeclaredThrowableException;

import com.stagepost.api.event.Acknowledgement;
import com.stagepost.api.event.DeliverEvent;
import com.stagepost.api.event.DeliveryOutcome;
import com.stagepost.sdk.handler.HandlerRegistry;
import com.stagepost.sdk.handler.TeamMethod;
import com.stagepost.sdk.json.SdkJson;
import com.stagepost.sdk.receive.DeliveredRecord;
import com.stagepost.sdk.receive.RecordChangedException;
import com.stagepost.sdk.retry.Retries;
import com.stagepost.sdk.retry.SafeCopy;
import com.stagepost.sdk.retry.StoppingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.transaction.support.TransactionOperations;

/**
 * Runs the team's method and writes the outcome to {@code workflow_inbox} in one transaction, so that a
 * delivery that arrives again is recognised and not saved twice.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class DeliveryHandler {

	private static final Logger log = LoggerFactory.getLogger(DeliveryHandler.class);

	private final HandlerRegistry methods;

	private final WorkflowInbox inbox;

	private final TransactionOperations transaction;

	private final SdkJson json;

	private final Retries retries;

	public DeliveryHandler(HandlerRegistry methods, WorkflowInbox inbox, TransactionOperations transaction,
			SdkJson json, Retries retries) {
		this.methods = methods;
		this.inbox = inbox;
		this.transaction = transaction;
		this.json = json;
		this.retries = retries;
	}

	/**
	 * Handles a delivery. When this returns, the outcome is committed.
	 * @return what to tell StagePost
	 */
	public Acknowledgement handle(DeliverEvent event) {
		try {
			return this.retries.run("Saving instance " + event.instanceId(), RecordChangedException.class,
					() -> inTransaction(event));
		}
		catch (StoppingException ex) {
			throw ex;
		}
		catch (RecordChangedException ex) {
			return saveSeparately(result(event, DeliveryOutcome.CONFLICT, null));
		}
		catch (Throwable ex) {
			return saveSeparately(result(event, DeliveryOutcome.FAILED, ErrorCodes.of(ex)));
		}
	}

	private Acknowledgement inTransaction(DeliverEvent event) throws Throwable {
		try {
			return this.transaction.execute(status -> handleOnce(event));
		}
		catch (UndeclaredThrowableException ex) {
			throw ex.getUndeclaredThrowable();
		}
	}

	private Acknowledgement handleOnce(DeliverEvent event) {
		Acknowledgement earlier = this.inbox.claim(event.instanceId(), event.attempt());
		if (earlier != null) {
			return earlier;
		}
		Acknowledgement result = callTeam(event);
		this.inbox.save(result);
		return result;
	}

	private Acknowledgement callTeam(DeliverEvent event) {
		TeamMethod method = this.methods.delivered(event.workflow());
		if (method == null) {
			log.error("No @OnDelivered method for workflow '{}'", event.workflow());
			return result(event, DeliveryOutcome.FAILED, ErrorCodes.NO_HANDLER);
		}
		Object data;
		try {
			data = this.json.fromMap(event.data(), method.dataType());
		}
		catch (RuntimeException ex) {
			log.error("The record of instance {} does not fit {}", event.instanceId(), method, SafeCopy.of(ex));
			return result(event, DeliveryOutcome.FAILED, ErrorCodes.BAD_DATA);
		}
		if (data == null) {
			return result(event, DeliveryOutcome.FAILED, ErrorCodes.BAD_DATA);
		}
		try {
			method.call(new DeliveredRecord<>(event.instanceId(), event.workflow(), event.endState(),
					event.recordKey(), event.baseVersion(), data));
		}
		catch (RuntimeException | Error ex) {
			throw ex;
		}
		catch (Throwable ex) {
			// rolls back and is unwrapped again in inTransaction
			throw new UndeclaredThrowableException(ex);
		}
		return result(event, DeliveryOutcome.SAVED, null);
	}

	// The transaction with the team's changes was rolled back, and the row with it.
	private Acknowledgement saveSeparately(Acknowledgement result) {
		return this.transaction.execute(status -> {
			Acknowledgement earlier = this.inbox.claim(result.instanceId(), result.attempt());
			if (earlier != null) {
				return earlier;
			}
			this.inbox.save(result);
			return result;
		});
	}

	private static Acknowledgement result(DeliverEvent event, DeliveryOutcome outcome, String errorCode) {
		return new Acknowledgement(event.instanceId(), event.attempt(), outcome, errorCode);
	}

}
