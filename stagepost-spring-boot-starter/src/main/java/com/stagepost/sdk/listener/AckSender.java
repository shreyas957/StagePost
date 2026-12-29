package com.stagepost.sdk.listener;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.stagepost.api.event.Acknowledgement;
import com.stagepost.sdk.json.SdkJson;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Sends acknowledgements and waits until Kafka has them.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class AckSender implements DisposableBean {

	private static final long LIMIT_SECONDS = 30;

	private final DefaultKafkaProducerFactory<String, String> producers;

	private final KafkaTemplate<String, String> kafka;

	private final String topic;

	private final SdkJson json;

	public AckSender(DefaultKafkaProducerFactory<String, String> producers, String topic, SdkJson json) {
		this.producers = producers;
		this.kafka = new KafkaTemplate<>(producers);
		this.topic = topic;
		this.json = json;
	}

	/** Fails if Kafka does not confirm it. The event is then handled again, which finds the saved outcome. */
	public void send(Acknowledgement result) {
		try {
			this.kafka.send(this.topic, result.instanceId().toString(), this.json.writeText(result))
				.get(LIMIT_SECONDS, TimeUnit.SECONDS);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Interrupted while sending an acknowledgement", ex);
		}
		catch (ExecutionException | TimeoutException ex) {
			throw new IllegalStateException("Kafka did not take the acknowledgement", ex);
		}
	}

	@Override
	public void destroy() {
		this.producers.destroy();
	}

}
