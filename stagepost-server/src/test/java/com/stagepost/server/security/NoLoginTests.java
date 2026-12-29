package com.stagepost.server.security;

import com.stagepost.api.ErrorCode;
import com.stagepost.server.page.SignedOutController;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the server does without a login: it refuses even requests that send the headers of the test login,
 * and shows only the page after signing out. Needs no database, Kafka or Docker.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@WebMvcTest({ NoLoginTests.SampleController.class, SignedOutController.class })
@Import({ SecurityConfiguration.class, NoLoginTests.SampleController.class })
class NoLoginTests {

	@Autowired
	private MockMvcTester mvc;

	@Test
	void testHeadersAreIgnored() {
		MvcTestResult result = mvc.get().uri("/api/sample").header("X-Dev-User", "user-01").exchange();
		assertThat(result).hasStatus(401).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(ErrorCode.NOT_SIGNED_IN.name());
	}

	@Test
	void thePageAfterSigningOutOpens() {
		assertThat(mvc.get().uri("/signed-out")).hasStatusOk()
			.bodyText()
			.contains("You are signed out", "Sign in again")
			.doesNotContain("My inbox");
	}

	@RestController
	static class SampleController {

		@GetMapping("/api/sample")
		void sample() {
		}

	}

}
