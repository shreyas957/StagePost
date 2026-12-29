package com.stagepost.core.instance;

import java.time.Instant;
import java.util.UUID;

/**
 * One entry of a record into a state. The active visit is the current state.
 *
 * <p>Created: 2026-12-29
 *
 * @param leftAt null while active
 * @author Shreyas
 * @since 0.0.1
 */
public record StateVisit(UUID instanceId, int visit, String state, boolean active, Instant enteredAt, Instant leftAt) {
}
