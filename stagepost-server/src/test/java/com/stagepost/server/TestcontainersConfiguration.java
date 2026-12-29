package com.stagepost.server;

import org.springframework.boot.flyway.autoconfigure.FlywayConnectionDetails;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	KafkaContainer kafkaContainer() {
		return new KafkaContainer(DockerImageName.parse("apache/kafka-native:4.4.0"));
	}

	@Bean
	@ServiceConnection(type = FlywayConnectionDetails.class)
	PostgreSQLContainer postgresContainer() {
		return new PostgreSQLContainer(DockerImageName.parse("postgres:18"))
			.withInitScript("create-app-user.sql");
	}

	// Only the address: the application keeps its own user from application.properties.
	@Bean
	DynamicPropertyRegistrar databaseUrl(PostgreSQLContainer postgres) {
		return registry -> registry.add("spring.datasource.url", postgres::getJdbcUrl);
	}

}
