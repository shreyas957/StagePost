package com.stagepost.sdk.listener;

import java.time.Duration;
import java.util.Map;

import com.stagepost.sdk.retry.Pause;

import org.springframework.context.SmartLifecycle;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

/**
 * Reads the application's event topic while the application runs. An event that cannot be handled, for
 * example because the database is down, is tried again until it can.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class EventContainer implements SmartLifecycle {

	private static final Duration LONGEST_WAIT = Duration.ofSeconds(30);

	private final ConcurrentMessageListenerContainer<String, String> container;

	private final Pause pause;

	public EventContainer(ConsumerFactory<String, String> consumers, String topic, EventListener listener,
			Pause pause) {
		ContainerProperties settings = new ContainerProperties(topic);
		settings.setMessageListener(listener);
		settings.setAckMode(ContainerProperties.AckMode.RECORD);
		// by default, the container stops for good when Kafka refuses its login once
		settings.setAuthExceptionRetryInterval(LONGEST_WAIT);
		this.container = new ConcurrentMessageListenerContainer<>(consumers, settings);
		this.container.setBeanName("stagepost-events");
		this.container.setCommonErrorHandler(tryForEver());
		this.pause = pause;
	}

	private static DefaultErrorHandler tryForEver() {
		ExponentialBackOff waits = new ExponentialBackOff(1000, 2);
		waits.setMaxInterval(LONGEST_WAIT.toMillis());
		DefaultErrorHandler errors = new DefaultErrorHandler(waits);
		// by default, some exceptions are skipped at once, which would lose a delivery
		errors.setClassifications(Map.of(), true);
		return errors;
	}

	@Override
	public void start() {
		this.pause.start();
		this.container.start();
	}

	@Override
	public void stop() {
		this.pause.stop();
		this.container.stop();
	}

	@Override
	public boolean isRunning() {
		return this.container.isRunning();
	}

	@Override
	public int getPhase() {
		return this.container.getPhase();
	}

}
