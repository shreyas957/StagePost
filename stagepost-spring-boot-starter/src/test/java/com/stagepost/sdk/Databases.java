package com.stagepost.sdk;

import javax.sql.DataSource;

import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/**
 * Test code only: a team's PostgreSQL database with the SDK's own SQL file and one business table.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public final class Databases {

	private Databases() {
	}

	public static PostgreSQLContainer postgres() {
		return new PostgreSQLContainer(DockerImageName.parse("postgres:18"));
	}

	public static DataSource connect(PostgreSQLContainer postgres) {
		return new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
	}

	public static void createTables(DataSource database) {
		ResourceDatabasePopulator scripts = new ResourceDatabasePopulator(
				new ClassPathResource("stagepost/workflow_inbox.sql"), new ClassPathResource("loan.sql"));
		scripts.execute(database);
	}

}
