package com.stagepost.sdk.delivery;

import java.util.UUID;

import com.stagepost.api.event.Acknowledgement;
import com.stagepost.api.event.DeliveryOutcome;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * The table {@code workflow_inbox} in the team's database: which deliveries were handled, and how.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class WorkflowInbox {

	private final JdbcClient jdbc;

	public WorkflowInbox(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** Fails if the table or one of its columns is missing. */
	public void checkTable() {
		try {
			this.jdbc.sql("""
					select instance_id, last_attempt, outcome, error_code, updated_at
					from workflow_inbox where 1 = 0""").query().listOfRows();
		}
		catch (DataAccessException ex) {
			throw new IllegalStateException("The StagePost SDK needs the table workflow_inbox in this application's"
					+ " database. Add stagepost/workflow_inbox.sql from the SDK's jar to your migrations", ex);
		}
	}

	/**
	 * Locks the row of an instance until the transaction ends, and creates it if needed.
	 * @return the earlier acknowledgement if this attempt needs no work, otherwise null
	 */
	public Acknowledgement claim(UUID instanceId, int attempt) {
		this.jdbc.sql("""
				insert into workflow_inbox (instance_id, last_attempt) values (:id, :attempt)
				on conflict (instance_id) do nothing""")
			.param("id", instanceId)
			.param("attempt", attempt)
			.update();
		Row row = this.jdbc.sql("""
				select last_attempt, outcome, error_code from workflow_inbox
				where instance_id = :id for update""")
			.param("id", instanceId)
			.query((rs, number) -> new Row(rs.getInt("last_attempt"), rs.getString("outcome"),
					rs.getString("error_code")))
			.single();
		if (row.outcome() == null) {
			return null;
		}
		DeliveryOutcome outcome = DeliveryOutcome.valueOf(row.outcome());
		if (outcome == DeliveryOutcome.FAILED && attempt > row.lastAttempt()) {
			return null;
		}
		return new Acknowledgement(instanceId, Math.max(attempt, row.lastAttempt()), outcome, row.errorCode());
	}

	/** Must follow {@link #claim} in the same transaction. */
	public void save(Acknowledgement result) {
		this.jdbc.sql("""
				update workflow_inbox
				set last_attempt = :attempt, outcome = :outcome, error_code = :errorCode, updated_at = now()
				where instance_id = :id""")
			.param("attempt", result.attempt())
			.param("outcome", result.outcome().name())
			.param("errorCode", result.errorCode())
			.param("id", result.instanceId())
			.update();
	}

	private record Row(int lastAttempt, String outcome, String errorCode) {
	}

}
