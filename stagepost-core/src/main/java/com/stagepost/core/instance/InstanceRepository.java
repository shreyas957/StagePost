package com.stagepost.core.instance;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Stores instances together with their revisions, visits and actions, because they always change
 * together.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public interface InstanceRepository {

	/**
	 * Returns false if the idempotency key is already used, or the record already has an open instance and
	 * only one is allowed. Waits for another start of the same record to finish.
	 */
	boolean insert(WorkflowInstance instance);

	Optional<WorkflowInstance> find(UUID id);

	/** Locks the instance until the transaction ends. Every change begins with this. */
	Optional<WorkflowInstance> lock(UUID id);

	Optional<WorkflowInstance> findByIdempotencyKey(long clientServiceId, String idempotencyKey);

	Optional<WorkflowInstance> findOpen(long clientServiceId, String recordType, String recordKey);

	/** Changes the status, after checking that the change is allowed. */
	void changeStatus(WorkflowInstance instance, InstanceStatus next, String errorCode);

	/** Changes the status to {@code DELIVERING} and starts the next attempt. Returns its number. */
	int startDelivery(WorkflowInstance instance);

	void changeErrorCode(UUID id, String errorCode);

	/** Starts the wait for an acknowledgement, unless the delivery is no longer current. */
	void markDeliverySent(UUID id, int attempt, Instant sentAt);

	/** Locks deliveries that were sent before this time. Skips rows that others have locked. */
	List<WorkflowInstance> lockWithoutAcknowledgement(Instant sentBefore, int limit);

	/** Adds a version of the data and makes it the current one. */
	void insertRevision(InstanceRevision revision);

	Optional<InstanceRevision> findRevision(UUID instanceId, int revision);

	/** Oldest first. */
	List<InstanceRevision> findRevisions(UUID instanceId);

	/** Leaves the current state, if there is one, and enters another. */
	void enter(UUID instanceId, int visit, String state);

	/** Oldest first. The last one is the current state. */
	List<StateVisit> findVisits(UUID instanceId);

	void insertAction(StateAction action);

	/** Oldest first. */
	List<StateAction> findActions(UUID instanceId);

	/** Versions that running or failed instances follow. */
	List<Long> findVersionsInUse();

	/** Records waiting for this person, longest wait first. */
	List<InstanceRow> findWaiting(List<InboxPlace> places, String personId, int limit);

	/** Failed deliveries that this person did not start, longest wait first. */
	List<InstanceRow> findFailedDeliveries(List<Long> versionIds, String personId, int limit);

	/** Newest first. */
	List<InstanceRow> findStartedBy(String personId, int limit);

	/** Newest first. */
	List<InstanceRow> findByClients(List<Long> clientServiceIds, int limit);

}
