package com.stagepost.sdk.listener;

import com.stagepost.api.event.DeliverEvent;
import com.stagepost.api.event.EndedEvent;
import com.stagepost.api.event.StateEnteredEvent;
import com.stagepost.api.event.WorkflowEvent;
import com.stagepost.sdk.delivery.DeliveryHandler;
import com.stagepost.sdk.json.SdkJson;
import com.stagepost.sdk.retry.SafeCopy;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

import org.springframework.kafka.listener.MessageListener;

/**
 * Handles one event from Kafka. When this returns, the event counts as read; when it throws, the event
 * comes again.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class EventListener implements MessageListener<String, String> {

	private static final Logger log = LoggerFactory.getLogger(EventListener.class);

	private final DeliveryHandler deliveries;

	private final NotificationHandler notifications;

	private final AckSender acknowledgements;

	private final SdkJson json;

	public EventListener(DeliveryHandler deliveries, NotificationHandler notifications, AckSender acknowledgements,
			SdkJson json) {
		this.deliveries = deliveries;
		this.notifications = notifications;
		this.acknowledgements = acknowledgements;
		this.json = json;
	}

	@Override
	public void onMessage(ConsumerRecord<String, String> message) {
		WorkflowEvent event = read(message);
		try {
			switch (event) {
				case DeliverEvent deliver -> this.acknowledgements.send(this.deliveries.handle(deliver));
				case EndedEvent ended -> this.notifications.handle(ended);
				case StateEnteredEvent state -> this.notifications.handle(state);
				case null -> {
				}
			}
		}
		catch (RuntimeException ex) {
			// Spring Kafka logs what is thrown here, and messages can contain record data
			throw new EventNotHandledException(SafeCopy.of(ex));
		}
	}

	// An event that cannot be read would block the topic for ever, so it is skipped. If it was a delivery,
	// StagePost gets no acknowledgement and offers a retry.
	private WorkflowEvent read(ConsumerRecord<String, String> message) {
		try {
			JsonNode event = this.json.readTree(message.value());
			String type = event.path("type").asString("");
			WorkflowEvent read = switch (type) {
				case "DELIVER" -> this.json.read(event, DeliverEvent.class);
				case "ENDED" -> this.json.read(event, EndedEvent.class);
				case "STATE_ENTERED" -> this.json.read(event, StateEnteredEvent.class);
				default -> null;
			};
			if (read != null && read.instanceId() != null && read.workflow() != null) {
				return read;
			}
		}
		catch (JacksonException | IllegalArgumentException ex) {
			// logged below, without the message's content
		}
		log.error("Skipped an event that this SDK cannot read, at {}-{} offset {}", message.topic(),
				message.partition(), message.offset());
		return null;
	}

}
