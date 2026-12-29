package com.stagepost.sdk.config;

import com.stagepost.sdk.json.SdkJson;
import com.stagepost.sdk.login.ServiceLogin;
import com.stagepost.sdk.login.StarterIdProvider;
import com.stagepost.sdk.start.Workflows;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.HttpRedirects;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.web.client.RestClient;

/**
 * Sets up the SDK. Its Kafka, transaction and JSON helpers are not beans, because Spring Boot would then
 * leave out the application's own.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@AutoConfiguration(afterName = "org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientAutoConfiguration")
@ConditionalOnProperty(name = "stagepost.enabled", matchIfMissing = true)
@EnableConfigurationProperties(StagePostProperties.class)
@Import({ OAuth2LoginConfiguration.class, StarterIdConfiguration.class, ListenerConfiguration.class })
public class StagePostAutoConfiguration {

	@Bean
	SdkJson stagePostJson(ObjectProvider<JsonMapper> applicationMapper) {
		return new SdkJson(applicationMapper.getIfAvailable(() -> JsonMapper.builder().build()));
	}

	@Bean
	@ConditionalOnMissingBean
	Workflows stagePostWorkflows(StagePostProperties settings, RestClient.Builder restClient,
			ObjectProvider<ClientHttpRequestFactoryBuilder<?>> requestFactories,
			ObjectProvider<HttpClientSettings> httpSettings, SdkJson json, ObjectProvider<ServiceLogin> serviceLogin,
			ObjectProvider<StarterIdProvider> starterId) {
		HttpClientSettings limits = httpSettings.getIfAvailable(HttpClientSettings::defaults)
			.withTimeouts(settings.connectTimeout(), settings.readTimeout())
			.withRedirects(HttpRedirects.DONT_FOLLOW);
		// a copy, because the builder can be a single bean that the application also uses
		RestClient client = restClient.clone()
			.baseUrl(settings.url())
			.requestFactory(requestFactories.getIfAvailable(ClientHttpRequestFactoryBuilder::detect).build(limits))
			.build();
		return new Workflows(client, json, serviceLogin.getIfAvailable(() -> StagePostAutoConfiguration::noLogin),
				starterId.getIfAvailable(() -> () -> null));
	}

	private static void noLogin(Object headers) {
		throw new IllegalStateException("The StagePost SDK cannot sign in. Add spring-boot-starter-security-oauth2-client"
				+ " and the settings spring.security.oauth2.client.registration.stagepost.*, or a ServiceLogin bean");
	}

}
