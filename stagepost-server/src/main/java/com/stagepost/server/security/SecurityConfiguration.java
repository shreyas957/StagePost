package com.stagepost.server.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.oidc.web.logout.OidcClientInitiatedLogoutSuccessHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.util.Assert;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Every request needs a login. The API accepts only tokens and keeps no session; pages use a login in
 * the browser, a session and CSRF protection.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SecuritySettings.class)
@Import({ LoginProviderConfiguration.class, LoginConfiguration.class, ClaimsReader.class, BearerTokenReader.class })
class SecurityConfiguration {

	/** The name of the provider under {@code spring.security.oauth2.client.registration}. */
	private static final String REGISTRATION = "stagepost";

	/** A page that needs no login. */
	private static final String SIGNED_OUT = "/signed-out";

	private static final Logger log = LoggerFactory.getLogger(SecurityConfiguration.class);

	// The resolver passes both errors to ProblemHandler, so they look like all other errors.
	@Bean
	@Order(1)
	SecurityFilterChain apiSecurity(HttpSecurity http, BearerTokenReader tokens, OAuth2ResourceServerProperties settings,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) {
		String prefix = "spring.security.oauth2.resourceserver.jwt.";
		Assert.hasText(settings.getJwt().getIssuerUri(),
				() -> "Set " + prefix + "issuer-uri to the address of the login provider");
		Assert.notEmpty(settings.getJwt().getAudiences(),
				() -> "Set " + prefix + "audiences, or tokens made for other applications would work here");
		BearerTokenAuthenticationEntryPoint standardHeader = new BearerTokenAuthenticationEntryPoint();
		AuthenticationEntryPoint notSignedIn = (request, response, ex) -> {
			standardHeader.commence(request, response, ex);
			errors.resolveException(request, response, null, ex);
		};
		AccessDeniedHandler notPermitted = (request, response, ex) -> errors.resolveException(request, response, null,
				ex);
		// The second address describes the API for OAuth2 clients (RFC 9728). Every 401 answer names it.
		return http.securityMatcher("/api/**", "/.well-known/oauth-protected-resource/**")
			.authorizeHttpRequests(requests -> requests.anyRequest().authenticated())
			.oauth2ResourceServer(server -> server.jwt(jwt -> jwt.jwtAuthenticationConverter(tokens::read))
				.authenticationEntryPoint(notSignedIn)
				.accessDeniedHandler(notPermitted))
			.exceptionHandling(
					handling -> handling.authenticationEntryPoint(notSignedIn).accessDeniedHandler(notPermitted))
			// Without a session or cookie there is nothing for a CSRF attack to use.
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.csrf(AbstractHttpConfigurer::disable)
			.build();
	}

	@Bean
	@Order(2)
	SecurityFilterChain pageSecurity(HttpSecurity http, ClientRegistrationRepository registrations,
			OidcUserService people) {
		// Signing out here also signs out at the provider. Otherwise the next click would sign in again.
		OidcClientInitiatedLogoutSuccessHandler signOut = new OidcClientInitiatedLogoutSuccessHandler(registrations);
		signOut.setPostLogoutRedirectUri("{baseUrl}/");
		// Not every provider offers that. Any page that needs a login would then sign in again at once.
		signOut.setDefaultTargetUrl(SIGNED_OUT);
		return http
			.authorizeHttpRequests(requests -> requests
				.requestMatchers(SIGNED_OUT, "/error", "/css/**", "/js/**", "/images/**", "/favicon.ico")
				.permitAll()
				.anyRequest()
				.authenticated())
			.oauth2Login(login -> login
				// There is one provider, so go there directly instead of showing a list.
				.loginPage("/oauth2/authorization/" + REGISTRATION)
				.userInfoEndpoint(userInfo -> userInfo.oidcUserService(people))
				.authorizedClientRepository(new HttpSessionOAuth2AuthorizedClientRepository())
				.failureHandler(loginFailed()))
			.logout(logout -> logout.logoutSuccessHandler(signOut))
			.build();
	}

	// Going back to the login page would try again without end.
	private static AuthenticationFailureHandler loginFailed() {
		return (request, response, ex) -> {
			String reason = (ex instanceof OAuth2AuthenticationException oauth2) ? oauth2.getError().getErrorCode()
					: ex.getClass().getSimpleName();
			log.warn("Login failed: {}", reason);
			response.sendError(HttpStatus.UNAUTHORIZED.value());
		};
	}

}
