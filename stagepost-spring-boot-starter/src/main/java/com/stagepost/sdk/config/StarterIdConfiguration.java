package com.stagepost.sdk.config;

import com.stagepost.sdk.login.OidcStarterIdProvider;
import com.stagepost.sdk.login.StarterIdProvider;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Reads the starter from the current login, if the application has Spring Security with OAuth2.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass({ SecurityContextHolder.class, OAuth2AuthenticatedPrincipal.class, Jwt.class })
class StarterIdConfiguration {

	@Bean
	@ConditionalOnMissingBean(StarterIdProvider.class)
	OidcStarterIdProvider stagePostStarterId(StagePostProperties settings) {
		return new OidcStarterIdProvider(settings.personIdClaim());
	}

}
