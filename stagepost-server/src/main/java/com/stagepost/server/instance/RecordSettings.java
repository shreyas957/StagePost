package com.stagepost.server.instance;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * Settings for the records in instances.
 *
 * <p>Created: 2026-12-29
 *
 * @param maxSize largest record as JSON; must stay well below Kafka's message limit
 * @author Shreyas
 * @since 0.0.1
 */
@ConfigurationProperties("stagepost.record")
public record RecordSettings(@DefaultValue("256KB") DataSize maxSize) {
}
