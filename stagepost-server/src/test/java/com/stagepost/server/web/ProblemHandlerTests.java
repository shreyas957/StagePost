package com.stagepost.server.web;

import java.util.Map;

import com.stagepost.api.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

/**
 * Checks the error answers of {@link ProblemHandler}. Needs no database, Kafka or Docker.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@WebMvcTest(ProblemHandlerTests.SampleController.class)
@Import(ProblemHandlerTests.SampleController.class)
@WithMockUser
@ExtendWith(OutputCaptureExtension.class)
class ProblemHandlerTests {

	@Autowired
	private MockMvcTester mvc;

	@Test
	void unknownPath() {
		assertProblem(mvc.get().uri("/no-such-path").exchange(), 404, ErrorCode.NOT_FOUND);
	}

	@Test
	void unknownPathOpenedInABrowser() {
		assertProblem(mvc.get().uri("/no-such-path").accept(MediaType.TEXT_HTML).exchange(), 404,
				ErrorCode.NOT_FOUND);
	}

	@Test
	void brokenBody() {
		MvcTestResult result = post("{\"amount\": secret-value");
		assertProblem(result, 400, ErrorCode.BAD_REQUEST);
		assertThat(result).bodyText().doesNotContain("secret-value");
	}

	@Test
	void wrongMethodKeepsItsStatus() {
		assertProblem(mvc.get().uri("/sample").exchange(), 405, ErrorCode.BAD_REQUEST);
	}

	@Test
	void wrongTypeNamesTheFieldButNotTheValue() {
		MvcTestResult result = mvc.get().uri("/sample/secret-value").exchange();
		assertProblem(result, 400, ErrorCode.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Wrong type for 'number'");
	}

	@Test
	void unexpectedErrorHidesItsMessage(CapturedOutput output) {
		MvcTestResult result = post("{}");
		assertProblem(result, 500, ErrorCode.INTERNAL_ERROR);
		assertThat(result).bodyText().doesNotContain("secret-value");
		assertThat(output).contains("java.lang.IllegalStateException", "SampleController").doesNotContain("secret-value");
	}

	@Test
	void accessDenied() {
		assertProblem(mvc.get().uri("/denied").exchange(), 403, ErrorCode.NOT_PERMITTED);
	}

	private MvcTestResult post(String body) {
		return mvc.post().uri("/sample").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
	}

	private static void assertProblem(MvcTestResult result, int status, ErrorCode code) {
		assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code.name());
	}

	@RestController
	static class SampleController {

		@PostMapping("/sample")
		void fail(@RequestBody Map<String, Object> body) {
			throw new IllegalStateException("secret-value", new IllegalArgumentException("secret-value"));
		}

		@GetMapping("/sample/{number}")
		int number(@PathVariable int number) {
			return number;
		}

		@GetMapping("/denied")
		void denied() {
			throw new AccessDeniedException("no");
		}

	}

}
