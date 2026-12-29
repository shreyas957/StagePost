package com.stagepost.server.definition;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import com.stagepost.core.client.ClientService;
import com.stagepost.core.client.ClientServiceRepository;
import com.stagepost.server.sql.Times;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * {@code client_service} in PostgreSQL.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Repository
class JdbcClientServiceRepository implements ClientServiceRepository {

	private final JdbcClient jdbc;

	JdbcClientServiceRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<ClientService> insert(ClientService client) {
		return jdbc.sql("""
				insert into client_service (client_key, oauth_client_id, owner_role, page_url_host, created_by)
				values (:clientKey, :oauthClientId, :ownerRole, :pageUrlHost, :createdBy)
				on conflict do nothing
				returning *
				""")
			.param("clientKey", client.clientKey())
			.param("oauthClientId", client.oauthClientId())
			.param("ownerRole", client.ownerRole())
			.param("pageUrlHost", client.pageUrlHost())
			.param("createdBy", client.createdBy())
			.query(JdbcClientServiceRepository::client)
			.optional();
	}

	@Override
	public Optional<ClientService> find(long id) {
		return jdbc.sql("select * from client_service where id = :id")
			.param("id", id)
			.query(JdbcClientServiceRepository::client)
			.optional();
	}

	@Override
	public Optional<ClientService> findByClientKey(String clientKey) {
		return jdbc.sql("select * from client_service where client_key = :clientKey")
			.param("clientKey", clientKey)
			.query(JdbcClientServiceRepository::client)
			.optional();
	}

	@Override
	public Optional<ClientService> findByOauthClientId(String oauthClientId) {
		return jdbc.sql("select * from client_service where oauth_client_id = :oauthClientId")
			.param("oauthClientId", oauthClientId)
			.query(JdbcClientServiceRepository::client)
			.optional();
	}

	@Override
	public List<ClientService> findAll() {
		return jdbc.sql("select * from client_service order by client_key")
			.query(JdbcClientServiceRepository::client)
			.list();
	}

	@Override
	public void lock(long id) {
		jdbc.sql("select id from client_service where id = :id for update").param("id", id).query(Long.class).single();
	}

	private static ClientService client(ResultSet row, int number) throws SQLException {
		return new ClientService(row.getLong("id"), row.getString("client_key"), row.getString("oauth_client_id"),
				row.getString("owner_role"), row.getString("page_url_host"), row.getString("created_by"),
				Times.read(row, "created_at"));
	}

}
