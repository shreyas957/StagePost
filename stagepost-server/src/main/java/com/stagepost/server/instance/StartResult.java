package com.stagepost.server.instance;

import com.stagepost.api.instance.InstanceAnswer;

/**
 * The result of a start.
 *
 * <p>Created: 2026-12-29
 *
 * @param created false if the same request had already started this instance
 * @author Shreyas
 * @since 0.0.1
 */
public record StartResult(InstanceAnswer answer, boolean created) {
}
