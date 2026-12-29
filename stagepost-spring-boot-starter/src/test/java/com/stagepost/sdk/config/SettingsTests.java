package com.stagepost.sdk.config;

import com.stagepost.sdk.start.Workflows;
import org.junit.jupiter.api.Test;

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Missing or wrong settings stop the application with a message that says what to do.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class SettingsTests {

	private final ApplicationContextRunner app = new ApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(StagePostAutoConfiguration.class, RestClientAutoConfiguration.class))
		.withPropertyValues("stagepost.listener-enabled=false");

	@Test
	void theAddressAndTheKeyMustBeSet() {
		this.app.run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining("stagepost.url"));
		this.app.withPropertyValues("stagepost.url=http://localhost:8080")
			.run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining("stagepost.client-key"));
	}

	@Test
	void tooManyRetriesAreRefused() {
		this.app
			.withPropertyValues("stagepost.url=http://localhost:8080", "stagepost.client-key=lending",
					"stagepost.save-retries=11")
			.run(context -> assertThat(context).getFailure().rootCause().hasMessageContaining("save-retries"));
	}

	@Test
	void canBeSwitchedOff() {
		this.app.withPropertyValues("stagepost.enabled=false")
			.run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(Workflows.class));
	}

}
