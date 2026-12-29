package com.stagepost.server.definition;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import com.stagepost.core.workflow.VersionStatus;
import com.stagepost.core.workflow.VersionWarning;
import com.stagepost.core.workflow.WorkflowVersion;
import com.stagepost.core.workflow.WorkflowVersionRepository;
import com.stagepost.server.json.Json;
import com.stagepost.server.sql.Times;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * {@code workflow_version} in PostgreSQL.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Repository
class JdbcWorkflowVersionRepository implements WorkflowVersionRepository {

	private final JdbcClient jdbc;

	private final Json json;

	JdbcWorkflowVersionRepository(JdbcClient jdbc, Json json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	@Override
	public WorkflowVersion insertDraft(long clientServiceId, String workflowKey, String yaml,
			List<VersionWarning> warnings, String draftedBy) {
		return jdbc.sql("""
				insert into workflow_version (client_service_id, workflow_key, version, status, yaml, warnings, drafted_by)
				select :clientId, :workflowKey, coalesce(max(version), 0) + 1, 'DRAFT', :yaml, cast(:warnings as jsonb),
				       :draftedBy
				from workflow_version
				where client_service_id = :clientId and workflow_key = :workflowKey
				returning *
				""")
			.param("clientId", clientServiceId)
			.param("workflowKey", workflowKey)
			.param("yaml", yaml)
			.param("warnings", json.write(warnings))
			.param("draftedBy", draftedBy)
			.query(this::version)
			.single();
	}

	@Override
	public Optional<WorkflowVersion> find(long id) {
		return jdbc.sql("select * from workflow_version where id = :id")
			.param("id", id)
			.query(this::version)
			.optional();
	}

	@Override
	public Optional<WorkflowVersion> find(long clientServiceId, String workflowKey, int version) {
		return jdbc.sql("""
				select * from workflow_version
				where client_service_id = :clientId and workflow_key = :workflowKey and version = :version
				""")
			.param("clientId", clientServiceId)
			.param("workflowKey", workflowKey)
			.param("version", version)
			.query(this::version)
			.optional();
	}

	@Override
	public Optional<WorkflowVersion> findPublished(long clientServiceId, String workflowKey) {
		return jdbc.sql("""
				select * from workflow_version
				where client_service_id = :clientId and workflow_key = :workflowKey and status = 'PUBLISHED'
				""")
			.param("clientId", clientServiceId)
			.param("workflowKey", workflowKey)
			.query(this::version)
			.optional();
	}

	@Override
	public List<WorkflowVersion> findByClients(List<Long> clientServiceIds) {
		if (clientServiceIds.isEmpty()) {
			return List.of();
		}
		return jdbc.sql("""
				select * from workflow_version where client_service_id in (:clientIds)
				order by workflow_key, client_service_id, version desc
				""").param("clientIds", clientServiceIds).query(this::version).list();
	}

	@Override
	public void retirePublished(long clientServiceId, String workflowKey) {
		jdbc.sql("""
				update workflow_version set status = 'RETIRED'
				where client_service_id = :clientId and workflow_key = :workflowKey and status = 'PUBLISHED'
				""").param("clientId", clientServiceId).param("workflowKey", workflowKey).update();
	}

	@Override
	public void publish(long id, String publishedBy, List<VersionWarning> warnings, String warningsReason) {
		jdbc.sql("""
				update workflow_version
				set status = 'PUBLISHED', published_by = :publishedBy, published_at = now(),
				    warnings = cast(:warnings as jsonb), warnings_reason = :warningsReason
				where id = :id and status = 'DRAFT'
				""")
			.param("id", id)
			.param("publishedBy", publishedBy)
			.param("warnings", json.write(warnings))
			.param("warningsReason", warningsReason)
			.update();
	}

	private WorkflowVersion version(ResultSet row, int number) throws SQLException {
		return new WorkflowVersion(row.getLong("id"), row.getLong("client_service_id"), row.getString("workflow_key"),
				row.getInt("version"), VersionStatus.valueOf(row.getString("status")), row.getString("yaml"),
				List.of(json.read(row.getString("warnings"), VersionWarning[].class)), row.getString("warnings_reason"),
				row.getString("drafted_by"), Times.read(row, "drafted_at"), row.getString("published_by"),
				Times.read(row, "published_at"));
	}

}
