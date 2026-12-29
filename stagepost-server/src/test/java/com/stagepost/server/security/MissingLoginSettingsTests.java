package com.stagepost.server.security;

import com.stagepost.core.client.ClientServiceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientAutoConfiguration;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * The server must not start half configured, and must say what is missing.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class MissingLoginSettingsTests {

	private static final String ISSUER = "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://login.invalid";

	private static final String AUDIENCE = "spring.security.oauth2.resourceserver.jwt.audiences=stagepost";

	private static final String CLIENT = "spring.security.oauth2.client.registration.stagepost.client-id=stagepost-web";

	private static final String ROLES = "stagepost.security.roles-claim=roles";

	private final WebApplicationContextRunner server = new WebApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(WebMvcAutoConfiguration.class,
				ServletWebSecurityAutoConfiguration.class, OAuth2ClientAutoConfiguration.class,
				OAuth2ResourceServerAutoConfiguration.class))
		.withBean(ClientServiceRepository.class, () -> mock())
		.withPropertyValues("spring.security.oauth2.client.registration.stagepost.scope=openid,profile")
		.withUserConfiguration(SecurityConfiguration.class);

	@Test
	void startsWithAllOfThem() {
		server.withPropertyValues(ISSUER, AUDIENCE, CLIENT, ROLES).run(context -> assertThat(context).hasNotFailed());
	}

	@ParameterizedTest
	@ValueSource(strings = { ISSUER, AUDIENCE, CLIENT, ROLES })
	void doesNotStartWithoutOne(String missing) {
		String name = missing.substring(0, missing.indexOf('='));
		String words = switch (name.substring(name.lastIndexOf('.') + 1)) {
			case "client-id" -> "Client id of registration 'stagepost' must not be empty";
			case "roles-claim" -> "rolesClaim";
			default -> "Set " + name;
		};
		WebApplicationContextRunner incomplete = server;
		for (String setting : new String[] { ISSUER, AUDIENCE, CLIENT, ROLES }) {
			if (!setting.equals(missing)) {
				incomplete = incomplete.withPropertyValues(setting);
			}
		}
		incomplete.run(context -> assertThat(context).getFailure()
			.rootCause()
			.message()
			.contains(words));
	}

}
