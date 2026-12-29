package com.stagepost.server.instance;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.stagepost.core.ActorType;
import com.stagepost.core.instance.InboxPlace;
import com.stagepost.core.instance.InstanceRepository;
import com.stagepost.core.instance.InstanceRevision;
import com.stagepost.core.instance.InstanceRow;
import com.stagepost.core.instance.InstanceStatus;
import com.stagepost.core.instance.StateAction;
import com.stagepost.core.instance.StateVisit;
import com.stagepost.core.instance.WorkflowInstance;
import com.stagepost.server.json.Json;
import com.stagepost.server.sql.Times;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * {@code workflow_instance}, {@code instance_revision}, {@code state_visit} and {@code state_action} in
 * PostgreSQL. Times come from {@code clock_timestamp()}, because {@code now()} is the start of the
 * transaction, which can be before the previous change if this one had to wait for the lock.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Repository
class JdbcInstanceRepository implements InstanceRepository {

	private static final String ROWS = """
			select i.id, i.client_service_id, i.workflow_version_id, i.record_type, i.record_key, i.status,
			       i.error_code, i.starter_id, v.state, v.visit, v.entered_at
			from workflow_instance i
			join state_visit v on v.instance_id = i.id and v.active
			""";

	private final JdbcClient jdbc;

	private final Json json;

	JdbcInstanceRepository(JdbcClient jdbc, Json json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	@Override
	public boolean insert(WorkflowInstance instance) {
		return jdbc.sql("""
				insert into workflow_instance (id, client_service_id, workflow_version_id, record_type, record_key,
				    one_at_a_time, status, starter_id, starter_type, on_behalf_of, base_version, previous_data,
				    idempotency_key, request_hash, page_url)
				values (:id, :clientId, :versionId, :recordType, :recordKey, :oneAtATime, :status, :starterId,
				    :starterType, :onBehalfOf, :baseVersion, cast(:previousData as jsonb), :idempotencyKey, :requestHash,
				    :pageUrl)
				on conflict do nothing
				""")
			.param("id", instance.id())
			.param("clientId", instance.clientServiceId())
			.param("versionId", instance.workflowVersionId())
			.param("recordType", instance.recordType())
			.param("recordKey", instance.recordKey())
			.param("oneAtATime", instance.oneAtATime())
			.param("status", instance.status().name())
			.param("starterId", instance.starterId())
			.param("starterType", instance.starterType().name())
			.param("onBehalfOf", instance.onBehalfOf())
			.param("baseVersion", instance.baseVersion())
			.param("previousData", json.write(instance.previousData()))
			.param("idempotencyKey", instance.idempotencyKey())
			.param("requestHash", instance.requestHash())
			.param("pageUrl", instance.pageUrl())
			.update() == 1;
	}

	@Override
	public Optional<WorkflowInstance> find(UUID id) {
		return jdbc.sql("select * from workflow_instance where id = :id")
			.param("id", id)
			.query(this::instance)
			.optional();
	}

	@Override
	public Optional<WorkflowInstance> lock(UUID id) {
		return jdbc.sql("select * from workflow_instance where id = :id for update")
			.param("id", id)
			.query(this::instance)
			.optional();
	}

	@Override
	public Optional<WorkflowInstance> findByIdempotencyKey(long clientServiceId, String idempotencyKey) {
		return jdbc.sql("""
				select * from workflow_instance where client_service_id = :clientId and idempotency_key = :key
				""").param("clientId", clientServiceId).param("key", idempotencyKey).query(this::instance).optional();
	}

	@Override
	public Optional<WorkflowInstance> findOpen(long clientServiceId, String recordType, String recordKey) {
		return jdbc.sql("""
				select * from workflow_instance
				where client_service_id = :clientId and record_type = :recordType and record_key = :recordKey
				  and one_at_a_time and status in ('RUNNING', 'DELIVERING', 'DELIVERY_FAILED')
				""")
			.param("clientId", clientServiceId)
			.param("recordType", recordType)
			.param("recordKey", recordKey)
			.query(this::instance)
			.optional();
	}

	@Override
	public void changeStatus(WorkflowInstance instance, InstanceStatus next, String errorCode) {
		requireAllowed(instance, next);
		changedOne(jdbc.sql("""
				update workflow_instance
				set status = :next, error_code = :errorCode, updated_at = clock_timestamp()
				where id = :id and status = :current
				""")
			.param("next", next.name())
			.param("errorCode", errorCode)
			.param("id", instance.id())
			.param("current", instance.status().name())
			.update());
	}

	@Override
	public int startDelivery(WorkflowInstance instance) {
		requireAllowed(instance, InstanceStatus.DELIVERING);
		return jdbc.sql("""
				update workflow_instance
				set status = 'DELIVERING', attempt = attempt + 1, delivery_sent_at = null, error_code = null,
				    updated_at = clock_timestamp()
				where id = :id and status = :current
				returning attempt
				""")
			.param("id", instance.id())
			.param("current", instance.status().name())
			.query(Integer.class)
			.single();
	}

	@Override
	public void changeErrorCode(UUID id, String errorCode) {
		changedOne(jdbc.sql("""
				update workflow_instance set error_code = :errorCode, updated_at = clock_timestamp() where id = :id
				""").param("errorCode", errorCode).param("id", id).update());
	}

	@Override
	public void markDeliverySent(UUID id, int attempt, Instant sentAt) {
		jdbc.sql("""
				update workflow_instance set delivery_sent_at = :sentAt
				where id = :id and status = 'DELIVERING' and attempt = :attempt
				""").param("sentAt", Times.toSql(sentAt)).param("id", id).param("attempt", attempt).update();
	}

	@Override
	public List<WorkflowInstance> lockWithoutAcknowledgement(Instant sentBefore, int limit) {
		return jdbc.sql("""
				select * from workflow_instance
				where status = 'DELIVERING' and delivery_sent_at < :sentBefore
				order by delivery_sent_at
				limit :limit
				for update skip locked
				""").param("sentBefore", Times.toSql(sentBefore)).param("limit", limit).query(this::instance).list();
	}

	@Override
	public void insertRevision(InstanceRevision revision) {
		jdbc.sql("""
				insert into instance_revision (instance_id, revision, data, state, changed_by, changed_at)
				values (:id, :revision, cast(:data as jsonb), :state, :changedBy, clock_timestamp())
				""")
			.param("id", revision.instanceId())
			.param("revision", revision.revision())
			.param("data", json.write(revision.data()))
			.param("state", revision.state())
			.param("changedBy", revision.changedBy())
			.update();
		changedOne(jdbc.sql("""
				update workflow_instance set revision = :revision, updated_at = clock_timestamp() where id = :id
				""").param("revision", revision.revision()).param("id", revision.instanceId()).update());
	}

	@Override
	public Optional<InstanceRevision> findRevision(UUID instanceId, int revision) {
		return jdbc.sql("select * from instance_revision where instance_id = :id and revision = :revision")
			.param("id", instanceId)
			.param("revision", revision)
			.query(this::revision)
			.optional();
	}

	@Override
	public List<InstanceRevision> findRevisions(UUID instanceId) {
		return jdbc.sql("select * from instance_revision where instance_id = :id order by revision")
			.param("id", instanceId)
			.query(this::revision)
			.list();
	}

	@Override
	public void enter(UUID instanceId, int visit, String state) {
		jdbc.sql("""
				update state_visit set active = false, left_at = clock_timestamp() where instance_id = :id and active
				""").param("id", instanceId).update();
		jdbc.sql("""
				insert into state_visit (instance_id, visit, state, active, entered_at)
				values (:id, :visit, :state, true, clock_timestamp())
				""").param("id", instanceId).param("visit", visit).param("state", state).update();
	}

	@Override
	public List<StateVisit> findVisits(UUID instanceId) {
		return jdbc.sql("select * from state_visit where instance_id = :id order by visit")
			.param("id", instanceId)
			.query((row, number) -> new StateVisit(instanceId, row.getInt("visit"), row.getString("state"),
					row.getBoolean("active"), Times.read(row, "entered_at"), Times.read(row, "left_at")))
			.list();
	}

	@Override
	public void insertAction(StateAction action) {
		jdbc.sql("""
				insert into state_action (instance_id, visit, actor_id, actor_type, on_behalf_of, action, comment,
				    revision, acted_at)
				values (:id, :visit, :actorId, :actorType, :onBehalfOf, :action, :comment, :revision,
				    clock_timestamp())
				""")
			.param("id", action.instanceId())
			.param("visit", action.visit())
			.param("actorId", action.actorId())
			.param("actorType", action.actorType().name())
			.param("onBehalfOf", action.onBehalfOf())
			.param("action", action.action())
			.param("comment", action.comment())
			.param("revision", action.revision())
			.update();
	}

	@Override
	public List<StateAction> findActions(UUID instanceId) {
		return jdbc.sql("select * from state_action where instance_id = :id order by id")
			.param("id", instanceId)
			.query((row, number) -> new StateAction(row.getLong("id"), instanceId, row.getInt("visit"),
					row.getString("actor_id"), ActorType.valueOf(row.getString("actor_type")),
					row.getString("on_behalf_of"), row.getString("action"), row.getString("comment"),
					row.getInt("revision"), Times.read(row, "acted_at")))
			.list();
	}

	@Override
	public List<Long> findVersionsInUse() {
		return jdbc.sql("""
				select distinct workflow_version_id from workflow_instance where status in ('RUNNING', 'DELIVERY_FAILED')
				""").query(Long.class).list();
	}

	@Override
	public List<InstanceRow> findWaiting(List<InboxPlace> places, String personId, int limit) {
		if (places.isEmpty()) {
			return List.of();
		}
		List<Map<String, Object>> rows = places.stream()
			.map(place -> Map.<String, Object>of("version_id", place.versionId(), "state", place.state(),
					"starter_only", place.starterOnly(), "not_starter", place.notStarter(), "not_states",
					place.notStates()))
			.toList();
		return jdbc.sql(ROWS + """
				join jsonb_to_recordset(cast(:places as jsonb))
				       as p(version_id bigint, state text, starter_only boolean, not_starter boolean, not_states jsonb)
				  on p.version_id = i.workflow_version_id and p.state = v.state
				where i.status = 'RUNNING'
				  and (not p.starter_only or i.starter_id = :me)
				  and (not p.not_starter or i.starter_id <> :me)
				  and not exists (
				    select 1 from state_action a
				    join state_visit av on av.instance_id = a.instance_id and av.visit = a.visit
				    where a.instance_id = i.id and a.actor_id = :me
				      and (a.visit = v.visit or jsonb_exists(p.not_states, av.state)))
				order by v.entered_at
				limit :limit
				""")
			.param("places", json.write(rows))
			.param("me", personId)
			.param("limit", limit)
			.query(JdbcInstanceRepository::row)
			.list();
	}

	@Override
	public List<InstanceRow> findFailedDeliveries(List<Long> versionIds, String personId, int limit) {
		if (versionIds.isEmpty()) {
			return List.of();
		}
		return jdbc.sql(ROWS + """
				where i.status = 'DELIVERY_FAILED' and i.workflow_version_id in (:versionIds) and i.starter_id <> :me
				order by v.entered_at
				limit :limit
				""")
			.param("versionIds", versionIds)
			.param("me", personId)
			.param("limit", limit)
			.query(JdbcInstanceRepository::row)
			.list();
	}

	@Override
	public List<InstanceRow> findStartedBy(String personId, int limit) {
		return jdbc.sql(ROWS + "where i.starter_id = :me order by i.created_at desc limit :limit")
			.param("me", personId)
			.param("limit", limit)
			.query(JdbcInstanceRepository::row)
			.list();
	}

	@Override
	public List<InstanceRow> findByClients(List<Long> clientServiceIds, int limit) {
		if (clientServiceIds.isEmpty()) {
			return List.of();
		}
		return jdbc.sql(ROWS + "where i.client_service_id in (:clientIds) order by i.created_at desc limit :limit")
			.param("clientIds", clientServiceIds)
			.param("limit", limit)
			.query(JdbcInstanceRepository::row)
			.list();
	}

	private WorkflowInstance instance(ResultSet row, int number) throws SQLException {
		return new WorkflowInstance(row.getObject("id", UUID.class), row.getLong("client_service_id"),
				row.getLong("workflow_version_id"), row.getString("record_type"), row.getString("record_key"),
				row.getBoolean("one_at_a_time"), InstanceStatus.valueOf(row.getString("status")),
				row.getInt("revision"), row.getInt("attempt"), row.getString("starter_id"),
				ActorType.valueOf(row.getString("starter_type")), row.getString("on_behalf_of"),
				row.getString("base_version"), json.read(row.getString("previous_data")),
				row.getString("idempotency_key"), row.getBytes("request_hash"), row.getString("page_url"),
				Times.read(row, "delivery_sent_at"), row.getString("error_code"), Times.read(row, "created_at"),
				Times.read(row, "updated_at"));
	}

	private InstanceRevision revision(ResultSet row, int number) throws SQLException {
		return new InstanceRevision(row.getObject("instance_id", UUID.class), row.getInt("revision"),
				json.read(row.getString("data")), row.getString("state"), row.getString("changed_by"),
				Times.read(row, "changed_at"));
	}

	private static InstanceRow row(ResultSet row, int number) throws SQLException {
		return new InstanceRow(row.getObject("id", UUID.class), row.getLong("client_service_id"),
				row.getLong("workflow_version_id"), row.getString("record_type"), row.getString("record_key"),
				InstanceStatus.valueOf(row.getString("status")), row.getString("error_code"),
				row.getString("starter_id"), row.getString("state"), row.getInt("visit"), Times.read(row, "entered_at"));
	}

	private static void requireAllowed(WorkflowInstance instance, InstanceStatus next) {
		if (!instance.status().canBecome(next)) {
			throw new IllegalStateException(instance + " cannot become " + next);
		}
	}

	private static void changedOne(int rows) {
		if (rows != 1) {
			throw new IllegalStateException("The instance is missing, or was changed without a lock");
		}
	}

}
