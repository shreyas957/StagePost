package com.stagepost.server.audit;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.stagepost.server.ServerIT;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks the audit chain, and that it finds a row someone changed.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class AuditIT extends ServerIT {

	@Autowired
	private AuditCheck check;

	@Test
	void everyChangeIsLoggedWithoutRecordData() {
		UUID id = startLoan(newClient("loan-application"), 987654);
		act("ben:LOAN_OFFICER", id, 1, "ask", Map.of(), "secret-comment").ok();
		act("officer-a", id, 2, "resubmit", Map.of("amount", 123456), null).ok();

		List<String> events = jdbc
			.sql("select event || ' ' || actor_type || ' ' || actor from audit_log where instance_id = :id order by seq")
			.param("id", id)
			.query(String.class)
			.list();
		assertThat(events.get(0)).startsWith("STARTED CLIENT client-");
		assertThat(events.subList(2, 6)).containsExactly("ACTED PERSON ben", "MOVED PERSON ben", "ACTED PERSON officer-a",
				"MOVED PERSON officer-a");
		String details = String.join("\n", jdbc.sql("select details from audit_log where instance_id = :id order by seq")
			.param("id", id)
			.query(String.class)
			.list());
		assertThat(details).contains("\"changed\":[\"amount\"]").doesNotContain("987654", "123456", "secret-comment");
		assertThat(check.firstBroken(id)).isEmpty();
	}

	@Test
	void aChangedRowBreaksTheChainThere() {
		UUID id = startBeneficiary(newClient("beneficiary-change"));
		act("carl:PAYMENTS_CHECKER", id, 1, "approve").ok();
		assertThat(check.firstBroken(id)).isEmpty();

		owner().sql("update audit_log set actor = 'someone else' where instance_id = :id and seq = 3").param("id", id)
			.update();

		assertThat(check.firstBroken(id)).hasValue(3);
	}

	@Test
	void aMissingRowBreaksTheChainThere() {
		UUID id = startBeneficiary(newClient("beneficiary-change"));
		act("carl:PAYMENTS_CHECKER", id, 1, "approve").ok();

		owner().sql("delete from audit_log where instance_id = :id and seq = 2").param("id", id).update();

		assertThat(check.firstBroken(id)).hasValue(2);
	}

}
