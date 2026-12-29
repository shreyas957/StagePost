package com.stagepost.server.outbox;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import com.stagepost.core.outbox.OutboxEvent;
import com.stagepost.core.outbox.OutboxRepository;
import com.stagepost.server.sql.Times;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * {@code outbox} in PostgreSQL.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Repository
class JdbcOutboxRepository implements OutboxRepository {

	/** Any number that nothing else in this database uses for an advisory lock. */
	private static final long PUBLISHER_LOCK = 7_824_365_001L;

	private final JdbcClient jdbc;

	JdbcOutboxRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void insert(UUID eventId, UUID instanceId, String topic, Integer deliveryAttempt, String payload) {
		jdbc.sql("""
				insert into outbox (event_id, instance_id, topic, delivery_attempt, payload)
				values (:eventId, :instanceId, :topic, cast(:attempt as int), cast(:payload as jsonb))
				""")
			.param("eventId", eventId)
			.param("instanceId", instanceId)
			.param("topic", topic)
			.param("attempt", deliveryAttempt)
			.param("payload", payload)
			.update();
	}

	@Override
	public boolean tryLock() {
		return jdbc.sql("select pg_try_advisory_xact_lock(:lock)")
			.param("lock", PUBLISHER_LOCK)
			.query(Boolean.class)
			.single();
	}

	@Override
	public List<OutboxEvent> findNext(Collection<String> skippedTopics, int limit) {
		// SQL does not allow an empty list, and no topic has an empty name
		List<String> skipped = new ArrayList<>(skippedTopics);
		skipped.add("");
		return jdbc.sql("""
				select o.* from outbox o
				where o.sent_at is null
				  and o.topic not in (:skipped)
				  and not exists (select 1 from outbox e
				                  where e.instance_id = o.instance_id and e.sent_at is null and e.id < o.id)
				order by o.id
				limit :limit
				""").param("skipped", skipped).param("limit", limit).query(JdbcOutboxRepository::event).list();
	}

	@Override
	public void markSent(long id, Instant sentAt) {
		jdbc.sql("update outbox set sent_at = :sentAt where id = :id")
			.param("sentAt", Times.toSql(sentAt))
			.param("id", id)
			.update();
	}

	private static OutboxEvent event(ResultSet row, int number) throws SQLException {
		return new OutboxEvent(row.getLong("id"), row.getObject("event_id", UUID.class),
				row.getObject("instance_id", UUID.class), row.getString("topic"),
				row.getObject("delivery_attempt", Integer.class), row.getString("payload"),
				Times.read(row, "created_at"), Times.read(row, "sent_at"));
	}

}
