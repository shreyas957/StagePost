package com.stagepost.sdk.config;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import com.stagepost.api.event.Topics;
import com.stagepost.sdk.delivery.DeliveryHandler;
import com.stagepost.sdk.delivery.StartupCheck;
import com.stagepost.sdk.delivery.WorkflowInbox;
import com.stagepost.sdk.handler.HandlerRegistry;
import com.stagepost.sdk.json.SdkJson;
import com.stagepost.sdk.listener.AckSender;
import com.stagepost.sdk.listener.EventContainer;
import com.stagepost.sdk.listener.EventListener;
import com.stagepost.sdk.listener.NotificationHandler;
import com.stagepost.sdk.retry.Pause;
import com.stagepost.sdk.retry.Retries;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;

import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.kafka.autoconfigure.KafkaConfigBuilder;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Receives events with the application's {@code spring.kafka} connection and its main database.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "stagepost.listener-enabled", matchIfMissing = true)
class ListenerConfiguration {

	private static final List<Duration> WAITS = List.of(Duration.ofSeconds(1), Duration.ofSeconds(5),
			Duration.ofSeconds(15));

	private static final int KAFKA_DEFAULT_MILLIS = 300_000;

	@Bean
	HandlerRegistry stagePostHandlerRegistry(ConfigurableListableBeanFactory beans) {
		return new HandlerRegistry(beans);
	}

	@Bean
	StartupCheck stagePostStartupCheck(DataSource dataSource, PlatformTransactionManager transactions) {
		return new StartupCheck(new WorkflowInbox(JdbcClient.create(dataSource)), dataSource,
				new TransactionTemplate(transactions));
	}

	@Bean
	AckSender stagePostAckSender(KafkaProperties kafka, KafkaConnectionDetails connection,
			StagePostProperties settings, SdkJson json) {
		Map<String, Object> config = KafkaConfigBuilder.of(kafka).producer().withConnectionDetails(connection).build();
		config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
		config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
		config.put(ProducerConfig.ACKS_CONFIG, "all");
		config.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
		// Without repeats Kafka accepts only these two, and the application may have set others for itself.
		config.put(ProducerConfig.RETRIES_CONFIG, Integer.MAX_VALUE);
		config.put(ProducerConfig.MAX_IN_FLIGHT_REQUESTS_PER_CONNECTION, 5);
		config.remove(ProducerConfig.TRANSACTIONAL_ID_CONFIG);
		config.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, 10_000);
		config.put(ProducerConfig.LINGER_MS_CONFIG, 0);
		config.put(ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 5_000);
		config.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 10_000);
		return new AckSender(new DefaultKafkaProducerFactory<>(config), Topics.acks(settings.clientKey()), json);
	}

	@Bean
	EventContainer stagePostEventContainer(KafkaProperties kafka, KafkaConnectionDetails connection,
			StagePostProperties settings, SdkJson json, HandlerRegistry methods, AckSender acknowledgements,
			DataSource dataSource, PlatformTransactionManager transactions) {
		Pause pause = new Pause();
		Retries retries = new Retries(settings.saveRetries(), WAITS, pause);
		DeliveryHandler deliveries = new DeliveryHandler(methods, new WorkflowInbox(JdbcClient.create(dataSource)),
				new TransactionTemplate(transactions), json, retries);
		EventListener listener = new EventListener(deliveries, new NotificationHandler(methods, retries),
				acknowledgements, json);
		return new EventContainer(new DefaultKafkaConsumerFactory<>(consumerConfig(kafka, connection, settings)),
				Topics.events(settings.clientKey()), listener, pause);
	}

	private static Map<String, Object> consumerConfig(KafkaProperties kafka, KafkaConnectionDetails connection,
			StagePostProperties settings) {
		Map<String, Object> config = KafkaConfigBuilder.of(kafka).consumer().withConnectionDetails(connection).build();
		config.put(ConsumerConfig.GROUP_ID_CONFIG, "stagepost-sdk-" + settings.clientKey());
		config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
		config.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
		config.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
		config.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
		// Kafka's time limit is per batch. With one event in it, waiting before a retry can never exceed it.
		config.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 1);
		config.put(ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG, timeForOneEvent(config));
		// StagePost creates the topics, perhaps after this application has started.
		config.put(ConsumerConfig.ALLOW_AUTO_CREATE_TOPICS_CONFIG, false);
		config.put(ConsumerConfig.METADATA_MAX_AGE_CONFIG, 30_000);
		return config;
	}

	// With less time than the retries need, Kafka would give a failing notification again and again.
	private static int timeForOneEvent(Map<String, Object> config) {
		Object own = config.get(ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG);
		return (own != null) ? Math.max(Integer.parseInt(own.toString().trim()), KAFKA_DEFAULT_MILLIS)
				: KAFKA_DEFAULT_MILLIS;
	}

}
