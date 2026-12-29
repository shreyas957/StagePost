package com.stagepost.server.delivery;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings for deliveries.
 *
 * <p>Created: 2026-12-29
 *
 * @param ackTimeout how long a team's application may take before the delivery counts as failed
 * @author Shreyas
 * @since 0.0.1
 */
@ConfigurationProperties("stagepost.delivery")
public record DeliverySettings(@DefaultValue("15m") Duration ackTimeout) {
}
