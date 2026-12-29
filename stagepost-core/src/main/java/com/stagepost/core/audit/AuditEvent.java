package com.stagepost.core.audit;

/**
 * What happened to an instance.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public enum AuditEvent {

	STARTED, ACTED, MOVED, CANCELLED, DELIVERY_REQUESTED, DELIVERED, CONFLICT, DELIVERY_FAILED, RETRIED,

	CLOSED_BY_PERSON

}
