package com.stagepost.server.security;

import java.util.Set;

import com.stagepost.api.ErrorCode;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks who the server thinks is calling, using the test login. Needs no database, Kafka or Docker.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@WebMvcTest(CurrentCallerTests.SampleController.class)
@Import({ SecurityConfiguration.class, SecurityContextCurrentCaller.class, HeaderLoginConfiguration.class,
		CurrentCallerTests.SampleController.class })
class CurrentCallerTests {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private SampleController controller;

	@Test
	void personWithRoles() {
		assertThat(mvc.post().uri("/api/caller").header("X-Dev-User", "user-officer-01")
			.header("X-Dev-Roles", "LOAN_OFFICER, loan-viewer")).hasStatusOk();
		assertThat(controller.caller)
			.isEqualTo(new Caller("user-officer-01", CallerType.PERSON, Set.of("LOAN_OFFICER", "loan-viewer"), null));
	}

	@Test
	void personWithoutRoles() {
		assertThat(mvc.post().uri("/api/caller").header("X-Dev-User", "user-01")).hasStatusOk();
		assertThat(controller.caller).isEqualTo(new Caller("user-01", CallerType.PERSON, Set.of(), null));
	}

	@Test
	void applicationNeverHasRoles() {
		assertThat(mvc.post().uri("/api/caller").header("X-Dev-Client", "lending-app")
			.header("X-Dev-Roles", "LOAN_OFFICER")).hasStatusOk();
		assertThat(controller.caller)
			.isEqualTo(new Caller("lending-app", CallerType.CLIENT, Set.of(), "lending-app"));
	}

	@Test
	void nobody() {
		assertNotSignedIn(mvc.post().uri("/api/caller").exchange());
	}

	@Test
	void rolesWithoutAUser() {
		assertNotSignedIn(mvc.post().uri("/api/caller").header("X-Dev-Roles", "LOAN_OFFICER").exchange());
	}

	@Test
	void userAndApplicationTogether() {
		assertNotSignedIn(mvc.post().uri("/api/caller").header("X-Dev-User", "user-01")
			.header("X-Dev-Client", "lending-app").exchange());
	}

	private static void assertNotSignedIn(MvcTestResult result) {
		assertThat(result).hasStatus(401).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(ErrorCode.NOT_SIGNED_IN.name());
	}

	@RestController
	static class SampleController {

		private final CurrentCaller currentCaller;

		private Caller caller;

		SampleController(CurrentCaller currentCaller) {
			this.currentCaller = currentCaller;
		}

		@PostMapping("/api/caller")
		void remember() {
			caller = currentCaller.get();
		}

	}

}
