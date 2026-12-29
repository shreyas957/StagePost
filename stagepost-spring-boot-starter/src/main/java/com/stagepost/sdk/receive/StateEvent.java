package com.stagepost.sdk.receive;

import java.util.UUID;

/**
 * A record entered a state with {@code notify: true}.
 *
 * <p>Created: 2026-12-29
 *
 * @param instanceId ID of the instance in StagePost
 * @param workflow name of the workflow
 * @param state name of the state
 * @param visit number of the visit; a record can enter the same state again
 * @param recordKey what the record is about, as given at the start
 * @author Shreyas
 * @since 0.0.1
 */
public record StateEvent(UUID instanceId, String workflow, String state, int visit, String recordKey) {
}
