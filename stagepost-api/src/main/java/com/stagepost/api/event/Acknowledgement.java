package com.stagepost.api.event;

import java.util.UUID;

/**
 * A message on {@code workflow.acks.<client>}: what happened to one delivery.
 *
 * <p>Created: 2026-12-29
 *
 * @param instanceId ID of the instance
 * @param attempt the attempt from the {@link DeliverEvent}
 * @param outcome what happened
 * @param errorCode short reason in capital letters, digits and {@code _}, at most 64 characters, or null.
 * Never an exception's message, which can contain customer data
 * @author Shreyas
 * @since 0.0.1
 */
public record Acknowledgement(UUID instanceId, int attempt, DeliveryOutcome outcome, String errorCode) {
}
