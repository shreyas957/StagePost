package com.stagepost.sdk.receive;

import java.util.UUID;

/**
 * A record ended and will not be delivered.
 *
 * <p>Created: 2026-12-29
 *
 * @param instanceId ID of the instance in StagePost
 * @param workflow name of the workflow
 * @param status {@code CLOSED} if it reached an end state, {@code CANCELLED} if a person stopped it
 * @param endState the end state it reached, or null if it was cancelled
 * @param recordKey what the record is about, as given at the start
 * @author Shreyas
 * @since 0.0.1
 */
public record EndedEvent(UUID instanceId, String workflow, String status, String endState, String recordKey) {
}
