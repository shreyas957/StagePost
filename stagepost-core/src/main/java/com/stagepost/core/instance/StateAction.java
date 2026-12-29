package com.stagepost.core.instance;

import java.time.Instant;
import java.util.UUID;

import com.stagepost.core.ActorType;

/**
 * An action someone took.
 *
 * <p>Created: 2026-12-29
 *
 * @param id null until it is saved
 * @param onBehalfOf for v2; always null
 * @param comment the reason, or null
 * @param revision the data after this action's own changes, so what the person agreed to
 * @author Shreyas
 * @since 0.0.1
 */
public record StateAction(Long id, UUID instanceId, int visit, String actorId, ActorType actorType, String onBehalfOf,
		String action, String comment, int revision, Instant actedAt) {

	/** Leaves out the comment, which can contain customer data. */
	@Override
	public String toString() {
		return "StateAction[instanceId=" + instanceId + ", visit=" + visit + ", action=" + action + "]";
	}

}
