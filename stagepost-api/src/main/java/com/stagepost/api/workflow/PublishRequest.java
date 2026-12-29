package com.stagepost.api.workflow;

/**
 * Body of the publish request.
 *
 * <p>Created: 2026-12-29
 *
 * @param warningsReason why the warnings are accepted; needed only if there are any
 * @author Shreyas
 * @since 0.0.1
 */
public record PublishRequest(String warningsReason) {
}
