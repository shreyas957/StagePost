package com.stagepost.server.instance;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import com.stagepost.core.instance.InstanceRepository;
import com.stagepost.server.ServerIT;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Someone acts on a record at the very moment another person opens it.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class ReadWhileMovingIT extends ServerIT {

	@MockitoSpyBean
	private InstanceRepository instances;

	/** Old data with the new visit would let a person decide on something they have not seen. */
	@Test
	void showsTheRecordBeforeOrAfterTheMoveButNeverAMixture() {
		UUID id = startLoan(newClient("loan-application"), 1000);
		act("ben:LOAN_OFFICER", id, 1, "accept").ok();
		AtomicBoolean moved = new AtomicBoolean();
		Mockito.doAnswer(call -> {
			if (moved.compareAndSet(false, true)) {
				CompletableFuture
					.runAsync(() -> act("cleo:CREDIT_ANALYST", id, 2, "done", Map.of("riskScore", 90), null).ok())
					.join();
			}
			return call.callRealMethod();
		}).when(instances).findVisits(id);

		Answer seen = get("dana:LOAN_COMMITTEE", "/instances/" + id).ok();

		assertThat(moved).isTrue();
		assertThat(seen.body().path("visit").asInt() + "/" + seen.body().path("revision").asInt()).isIn("2/1", "4/2");
	}

}
