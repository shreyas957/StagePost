package com.stagepost.server.outbox;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings for sending events.
 *
 * <p>Created: 2026-12-29
 *
 * @param topicPartitions partitions of a new topic; more partitions let a team read with more servers
 * @author Shreyas
 * @since 0.0.1
 */
@ConfigurationProperties("stagepost.outbox")
public record OutboxSettings(@DefaultValue("3") int topicPartitions) {
}
