package com.stagepost.server.security;

import java.util.HashMap;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;

/**
 * How people sign in to the pages, through the OpenID Connect provider named in the settings.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Configuration(proxyBeanMethods = false)
class LoginConfiguration {

	@Bean
	OidcUserService oidcUserService(ClaimsReader claims) {
		OidcUserService service = new OidcUserService();
		service.setOidcUserConverter(source -> {
			OidcIdToken idToken = source.getUserRequest().getIdToken();
			// Roles may be in the ID token or in the provider's user info.
			Map<String, Object> all = new HashMap<>(idToken.getClaims());
			if (source.getUserInfo() != null) {
				source.getUserInfo().getClaims().forEach(all::putIfAbsent);
			}
			Caller caller = claims.readPerson(all)
				.orElseThrow(() -> new OAuth2AuthenticationException(new OAuth2Error("person_id_missing")));
			return new SignedInPerson(caller, idToken, source.getUserInfo());
		});
		return service;
	}

}
