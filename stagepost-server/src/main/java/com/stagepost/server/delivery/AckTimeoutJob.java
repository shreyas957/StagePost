package com.stagepost.server.delivery;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Regularly looks for deliveries that nobody acknowledged. Several servers can do this at the same
 * time.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component
class AckTimeoutJob {

	private final DeliveryService deliveries;

	AckTimeoutJob(DeliveryService deliveries) {
		this.deliveries = deliveries;
	}

	@Scheduled(fixedDelayString = "${stagepost.delivery.ack-check-interval:1m}")
	void run() {
		while (deliveries.failWithoutAcknowledgement()) {
			// a full batch means that there may be more
		}
	}

}
