package com.stagepost.server;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Checks what the database itself refuses, whatever the server's code does.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class SchemaIT extends ServerIT {

	private UUID id;

	private long clientId;

	private long versionId;

	@BeforeEach
	void startOne() {
		String client = newClient("beneficiary-change");
		id = startBeneficiary(client);
		clientId = jdbc.sql("select client_service_id from workflow_instance where id = :id").param("id", id)
			.query(Long.class).single();
		versionId = jdbc.sql("select workflow_version_id from workflow_instance where id = :id").param("id", id)
			.query(Long.class).single();
	}

	@Test
	void oneActiveState() {
		assertDuplicate("insert into state_visit (instance_id, visit, state, active) values (:id, 9, 'other', true)",
				"one_active_state");
	}

	@Test
	void oneActionPerPersonAndVisit() {
		String sql = "insert into state_action (instance_id, visit, actor_id, action, revision) values (:id, 1, 'x', 'approve', 1)";
		jdbc.sql(sql).param("id", id).update();
		assertDuplicate(sql, "one_action_per_person");
	}

	@Test
	void oneOpenInstancePerRecord() {
		assertDuplicate(copyOfInstance("'another key'", "true"), "one_open_instance_per_record");
		assertThat(jdbc.sql(copyOfInstance("'a third key'", "false")).param("id", id).update()).isEqualTo(1);
	}

	@Test
	void oneInstancePerIdempotencyKey() {
		assertDuplicate(copyOfInstance("idempotency_key", "false"), "one_instance_per_idempotency_key");
	}

	@Test
	void onePublishedVersion() {
		assertThatThrownBy(() -> jdbc.sql("""
				insert into workflow_version (client_service_id, workflow_key, version, status, yaml, drafted_by,
				    published_by, published_at)
				values (:client, 'beneficiary-change', 2, 'PUBLISHED', 'x', 'a', 'b', now())
				""").param("client", clientId).update()).isInstanceOf(DuplicateKeyException.class)
			.hasMessageContaining("one_published_version");
	}

	@Test
	void nobodyPublishesTheirOwnDraft() {
		assertThatThrownBy(() -> jdbc.sql("""
				insert into workflow_version (client_service_id, workflow_key, version, status, yaml, drafted_by,
				    published_by, published_at)
				values (:client, 'other', 1, 'PUBLISHED', 'x', 'a', 'a', now())
				""").param("client", clientId).update()).isInstanceOf(DataIntegrityViolationException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = { "update audit_log set actor = 'someone'", "delete from audit_log",
			"update instance_revision set changed_by = 'someone'", "update state_action set action = 'other'",
			"delete from state_action", "delete from outbox", "delete from workflow_instance", "truncate audit_log" })
	void theApplicationCannotRewriteHistory(String sql) {
		assertThatThrownBy(() -> jdbc.sql(sql).update()).isInstanceOf(DataAccessException.class)
			.rootCause()
			.hasMessageContaining("permission denied");
	}

	private String copyOfInstance(String key, String oneAtATime) {
		return """
				insert into workflow_instance (id, client_service_id, workflow_version_id, record_type, record_key,
				    one_at_a_time, status, starter_id, idempotency_key, request_hash)
				select gen_random_uuid(), client_service_id, workflow_version_id, record_type, record_key, %s, 'RUNNING',
				    starter_id, %s, request_hash
				from workflow_instance where id = :id
				""".formatted(oneAtATime, key);
	}

	private void assertDuplicate(String sql, String index) {
		assertThatThrownBy(() -> jdbc.sql(sql).param("id", id).update()).isInstanceOf(DuplicateKeyException.class)
			.hasMessageContaining(index);
	}

}
