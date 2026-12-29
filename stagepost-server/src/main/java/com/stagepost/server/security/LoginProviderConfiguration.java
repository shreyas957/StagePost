package com.stagepost.server.security;

import java.util.List;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientProperties;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientPropertiesMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.util.function.SingletonSupplier;

/**
 * Finds the login provider at the first login. Spring Boot would ask it for its addresses at startup, so
 * neither the server nor a test could start while the provider is down. The application class imports
 * this, which makes it count in every kind of test.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(OAuth2ClientProperties.class)
public class LoginProviderConfiguration {

	@Bean
	ClientRegistrationRepository clientRegistrationRepository(OAuth2ClientProperties properties) {
		SingletonSupplier<ClientRegistrationRepository> found = SingletonSupplier
			.of(() -> new InMemoryClientRegistrationRepository(
					List.copyOf(new OAuth2ClientPropertiesMapper(properties).asClientRegistrations().values())));
		// Not a SupplierClientRegistrationRepository: Spring Security lists its entries at startup.
		return id -> found.obtain().findByRegistrationId(id);
	}

}
