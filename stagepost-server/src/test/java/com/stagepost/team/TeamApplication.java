package com.stagepost.team;

import com.stagepost.sdk.login.ServiceLogin;
import com.stagepost.sdk.start.Workflows;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * The team's application. Its settings are in {@code team.properties}; addresses come from the test. It
 * also runs in a process of its own, so that a test can kill it.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration
public class TeamApplication {

	public static void main(String[] args) {
		start(args);
	}

	public static ConfigurableApplicationContext start(String... args) {
		SpringApplication application = new SpringApplicationBuilder(TeamApplication.class)
			.web(WebApplicationType.NONE)
			// Not application.properties, which is the server's
			.properties("spring.config.name=team")
			.build();
		return application.run(args);
	}

	/** The login by headers, which only the server's tests know. Without it, the SDK gets real tokens. */
	@Bean
	@ConditionalOnProperty("team.oauth-client-id")
	ServiceLogin serviceLogin(@Value("${team.oauth-client-id}") String clientId) {
		return headers -> headers.set("X-Dev-Client", clientId);
	}

	@Bean
	TeamRecords teamRecords(JdbcClient jdbc, Workflows workflows,
			@Value("${team.die-after-commit:false}") boolean dieAfterCommit) {
		return new TeamRecords(jdbc, workflows, dieAfterCommit);
	}

}
