package com.stagepost.sdk.config;

import com.stagepost.sdk.login.OAuth2ServiceLogin;
import com.stagepost.sdk.login.ServiceLogin;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Signs in to StagePost with OAuth2 client credentials, if the application has the OAuth2 client library.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(ClientRegistrationRepository.class)
class OAuth2LoginConfiguration {

	@Bean
	@ConditionalOnMissingBean(ServiceLogin.class)
	@ConditionalOnBean(ClientRegistrationRepository.class)
	OAuth2ServiceLogin stagePostServiceLogin(ClientRegistrationRepository registrations, StagePostProperties settings) {
		RestClientClientCredentialsTokenResponseClient tokens = new RestClientClientCredentialsTokenResponseClient();
		tokens.setRestClient(tokenClient(settings));
		tokens.addParametersConverter(request -> {
			MultiValueMap<String, String> more = new LinkedMultiValueMap<>();
			more.setAll(settings.tokenParameters());
			return more;
		});
		// not a bean, and with its own token store, so that the application's logins stay as they are
		OAuth2AuthorizedClientService kept = new InMemoryOAuth2AuthorizedClientService(registrations);
		AuthorizedClientServiceOAuth2AuthorizedClientManager clients = new AuthorizedClientServiceOAuth2AuthorizedClientManager(
				registrations, kept);
		clients.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder()
			.clientCredentials(credentials -> credentials.accessTokenResponseClient(tokens))
			.build());
		return new OAuth2ServiceLogin(clients, kept);
	}

	// Spring Security's own client has no time limits.
	private static RestClient tokenClient(StagePostProperties settings) {
		ClientHttpRequestFactory requests = ClientHttpRequestFactoryBuilder.detect()
			.build(HttpClientSettings.defaults().withTimeouts(settings.connectTimeout(), settings.readTimeout()));
		return RestClient.builder()
			.requestFactory(requests)
			.configureMessageConverters(converters -> converters.disableDefaults()
				.addCustomConverter(new FormHttpMessageConverter())
				.addCustomConverter(new OAuth2AccessTokenResponseHttpMessageConverter()))
			.defaultStatusHandler(new OAuth2ErrorResponseErrorHandler())
			.build();
	}

}
