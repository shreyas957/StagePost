package com.stagepost.server.audit;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.stagepost.core.audit.AuditActorType;
import com.stagepost.core.audit.AuditEntry;
import com.stagepost.core.audit.AuditEvent;
import com.stagepost.core.audit.AuditRepository;
import com.stagepost.server.sql.Times;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * {@code audit_log} in PostgreSQL.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Repository
class JdbcAuditRepository implements AuditRepository {

	private final JdbcClient jdbc;

	JdbcAuditRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void insert(AuditEntry entry) {
		jdbc.sql("""
				insert into audit_log (instance_id, seq, at, actor, actor_type, event, details, prev_hash, hash)
				values (:instanceId, :seq, :at, :actor, :actorType, :event, :details, :prevHash, :hash)
				""")
			.param("instanceId", entry.instanceId())
			.param("seq", entry.seq())
			.param("at", Times.toSql(entry.at()))
			.param("actor", entry.actor())
			.param("actorType", entry.actorType().name())
			.param("event", entry.event().name())
			.param("details", entry.details())
			.param("prevHash", entry.prevHash())
			.param("hash", entry.hash())
			.update();
	}

	@Override
	public Optional<AuditEntry> findLast(UUID instanceId) {
		return jdbc.sql("select * from audit_log where instance_id = :id order by seq desc limit 1")
			.param("id", instanceId)
			.query(JdbcAuditRepository::entry)
			.optional();
	}

	@Override
	public List<AuditEntry> findAll(UUID instanceId) {
		return jdbc.sql("select * from audit_log where instance_id = :id order by seq")
			.param("id", instanceId)
			.query(JdbcAuditRepository::entry)
			.list();
	}

	private static AuditEntry entry(ResultSet row, int number) throws SQLException {
		return new AuditEntry(row.getObject("instance_id", UUID.class), row.getLong("seq"), Times.read(row, "at"),
				row.getString("actor"), AuditActorType.valueOf(row.getString("actor_type")),
				AuditEvent.valueOf(row.getString("event")), row.getString("details"), row.getBytes("prev_hash"),
				row.getBytes("hash"));
	}

}
