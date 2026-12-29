package com.stagepost.api.event;

import java.util.UUID;

/**
 * A message on {@code workflow.events.<client>}. {@code type} says which of the records it is.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public sealed interface WorkflowEvent permits DeliverEvent, EndedEvent, StateEnteredEvent {

	UUID eventId();

	EventType type();

	UUID instanceId();

	String workflow();

	String recordKey();

}
