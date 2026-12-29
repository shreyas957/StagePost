package com.stagepost.server.security;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.util.StringUtils;

/**
 * Makes a person out of the claims of a token, for the API and the pages alike.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class ClaimsReader {

	private final SecuritySettings settings;

	ClaimsReader(SecuritySettings settings) {
		this.settings = settings;
	}

	/** Empty if the claims do not say who the person is. */
	Optional<Caller> readPerson(Map<String, Object> claims) {
		if (claims.get(settings.personIdClaim()) instanceof String id && StringUtils.hasText(id)) {
			return Optional.of(Caller.person(id, readRoles(claims)));
		}
		return Optional.empty();
	}

	/** Role names stay exactly as the provider wrote them. */
	private Set<String> readRoles(Map<String, Object> claims) {
		return switch (find(claims, settings.rolesClaim())) {
			case Collection<?> roles -> roles.stream()
				.filter(String.class::isInstance)
				.map(String.class::cast)
				.collect(Collectors.toUnmodifiableSet());
			case String role -> Set.of(role);
			case null, default -> Set.of();
		};
	}

	// Every dot can also be part of a name, as in https://example.com/roles.
	private static Object find(Map<?, ?> claims, String path) {
		Object value = claims.get(path);
		for (int dot = path.indexOf('.'); value == null && dot > 0; dot = path.indexOf('.', dot + 1)) {
			if (claims.get(path.substring(0, dot)) instanceof Map<?, ?> inner) {
				value = find(inner, path.substring(dot + 1));
			}
		}
		return value;
	}

}
