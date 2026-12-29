package com.stagepost.api.event;

/**
 * What the team's application did with a delivery.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public enum DeliveryOutcome {

	/** The team's method finished and its transaction is committed. */
	SAVED,

	/** The existing record had changed in the meantime. Nothing was saved. */
	CONFLICT,

	/** The team's method kept failing, or could not be called. Nothing was saved. */
	FAILED

}
