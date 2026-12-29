package com.stagepost.api.instance;

import java.util.UUID;

/**
 * Answer to a start, an action, a cancel, a retry and a close: where the instance is now.
 *
 * <p>Created: 2026-12-29
 *
 * @param instanceId ID of the instance
 * @param status status of the instance, such as {@code RUNNING}
 * @param state name of the current state, from the workflow file
 * @param visit number of the current visit
 * @param revision number of the current version of the data
 * @author Shreyas
 * @since 0.0.1
 */
public record InstanceAnswer(UUID instanceId, String status, String state, int visit, int revision) {
}
