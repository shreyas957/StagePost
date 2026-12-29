package com.stagepost.server.security;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Where the login provider puts things in its tokens, and which of its roles is StagePost's admin.
 * Changing the provider means changing these settings, not the code.
 *
 * @param rolesClaim path of the role list, such as {@code realm_access.roles}, {@code roles} or
 * {@code groups}
 * @param personIdClaim the person's ID; teams' applications must send the same ID as the starter
 * @param clientIdClaim the OAuth client that asked for an access token
 * @param adminRole who may register calling services and publish workflows
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Validated
@ConfigurationProperties("stagepost.security")
public record SecuritySettings(@NotBlank String rolesClaim, @NotBlank @DefaultValue("sub") String personIdClaim,
		@NotBlank @DefaultValue("azp") String clientIdClaim,
		@NotBlank @DefaultValue("STAGEPOST_ADMIN") String adminRole) {

}
