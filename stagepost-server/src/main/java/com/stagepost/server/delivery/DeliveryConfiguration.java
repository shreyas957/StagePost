package com.stagepost.server.delivery;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

/**
 * Settings and error handling for {@link AckListener}.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(DeliverySettings.class)
class DeliveryConfiguration {

	/**
	 * Never gives up, because only the database can fail here and a lost acknowledgement would leave a saved
	 * record marked as failed. Unreadable messages are skipped before this.
	 */
	@Bean
	CommonErrorHandler keepTrying() {
		ExponentialBackOff waits = new ExponentialBackOff(1000, 2);
		waits.setMaxInterval(30_000);
		return new DefaultErrorHandler(waits);
	}

}
