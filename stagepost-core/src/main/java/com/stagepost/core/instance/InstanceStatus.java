package com.stagepost.core.instance;

import java.util.Set;

/**
 * Where an instance stands for the service itself. The same for every workflow, unlike its state.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public enum InstanceStatus {

	RUNNING, DELIVERING, DELIVERED, DELIVERY_FAILED, CONFLICT, CLOSED, CANCELLED;

	/** The complete list of allowed changes. */
	public boolean canBecome(InstanceStatus next) {
		return switch (this) {
			case RUNNING -> Set.of(DELIVERING, CLOSED, CANCELLED).contains(next);
			case DELIVERING -> Set.of(DELIVERED, CONFLICT, DELIVERY_FAILED).contains(next);
			case DELIVERY_FAILED -> Set.of(DELIVERING, DELIVERED, CONFLICT, CANCELLED).contains(next);
			case DELIVERED, CONFLICT, CLOSED, CANCELLED -> false;
		};
	}

}
