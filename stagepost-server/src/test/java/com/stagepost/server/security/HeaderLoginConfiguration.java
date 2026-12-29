package com.stagepost.server.security;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

/**
 * Test code only: adds {@link HeaderLoginFilter} to the server's own security rules.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@TestConfiguration(proxyBeanMethods = false)
public class HeaderLoginConfiguration {

	@Bean
	Customizer<HttpSecurity> headerLogin() {
		return http -> http.addFilterBefore(new HeaderLoginFilter(), AnonymousAuthenticationFilter.class);
	}

}
