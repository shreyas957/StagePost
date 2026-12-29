package com.stagepost.server.security;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Finds roles and IDs in the different places where providers put them.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class ClaimsReaderTests {

	@Test
	void nestedList() {
		assertThat(roles("a.b.roles", Map.of("a", Map.of("b", Map.of("roles", List.of("X", "x"))))))
			.containsExactlyInAnyOrder("X", "x");
	}

	@Test
	void nameWithDots() {
		assertThat(roles("https://example.com/roles", Map.of("https://example.com/roles", List.of("X"))))
			.containsExactly("X");
	}

	@Test
	void nameWithDotsInsideAPath() {
		assertThat(roles("clients.stagepost.web.roles",
				Map.of("clients", Map.of("stagepost.web", Map.of("roles", List.of("X"))))))
			.containsExactly("X");
	}

	@Test
	void singleRoleAsText() {
		assertThat(roles("role", Map.of("role", "LOAN OFFICER"))).containsExactly("LOAN OFFICER");
	}

	@Test
	void somethingElseIsNoRole() {
		assertThat(roles("roles", Map.of("roles", Map.of("X", true)))).isEmpty();
		assertThat(roles("roles", Map.of("roles", List.of(1, "X")))).containsExactly("X");
		assertThat(roles("a.b", Map.of("a", "text"))).isEmpty();
	}

	@Test
	void nobodyWithoutAnId() {
		ClaimsReader reader = reader("roles");
		assertThat(reader.readPerson(Map.of())).isEmpty();
		assertThat(reader.readPerson(Map.of("sub", " "))).isEmpty();
	}

	private static Set<String> roles(String path, Map<String, Object> claims) {
		Map<String, Object> all = new HashMap<>(claims);
		all.put("sub", "person-01");
		return reader(path).readPerson(all).orElseThrow().roles();
	}

	private static ClaimsReader reader(String rolesClaim) {
		return new ClaimsReader(new SecuritySettings(rolesClaim, "sub", "azp", SignatureAlgorithm.RS256, "STAGEPOST_ADMIN"));
	}

}
