package com.stagepost.sdk.config;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.Assert;

/**
 * The SDK's settings.
 *
 * <p>Created: 2026-12-29
 *
 * @param enabled whether the SDK is active
 * @param url address of the StagePost server, such as {@code https://stagepost.example.com}
 * @param clientKey the key this application is registered under in StagePost
 * @param personIdClaim the login claim that holds a person's ID; must be the same as in the server
 * @param tokenParameters more fields for the token request, such as {@code audience}, for login providers that
 * need them
 * @param saveRetries how often a failed method is tried again, from 0 to 10
 * @param connectTimeout how long to wait for a connection to StagePost
 * @param readTimeout how long to wait for StagePost's answer, for each of the 3 tries
 * @param listenerEnabled whether to receive events; without it, neither Kafka nor {@code workflow_inbox} is
 * needed
 * @author Shreyas
 * @since 0.0.1
 */
@ConfigurationProperties("stagepost")
public record StagePostProperties(@DefaultValue("true") boolean enabled, URI url, String clientKey,
		@DefaultValue("sub") String personIdClaim, @DefaultValue Map<String, String> tokenParameters,
		@DefaultValue("3") int saveRetries, @DefaultValue("2s") Duration connectTimeout,
		@DefaultValue("10s") Duration readTimeout, @DefaultValue("true") boolean listenerEnabled) {

	// More retries could take longer than the 5 minutes Kafka allows for one event.
	private static final int MAX_RETRIES = 10;

	public StagePostProperties {
		Assert.notNull(url, "Set stagepost.url to the address of the StagePost server");
		Assert.hasText(clientKey, "Set stagepost.client-key to the key this application is registered under");
		Assert.hasText(personIdClaim, "stagepost.person-id-claim must not be empty");
		Assert.isTrue(saveRetries >= 0 && saveRetries <= MAX_RETRIES, "stagepost.save-retries must be 0 to 10");
	}

}
