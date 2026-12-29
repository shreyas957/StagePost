package com.stagepost.sdk.delivery;

import javax.sql.DataSource;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.ResourceTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Stops the application from starting if deliveries could not be saved safely: the table is missing, or
 * the transaction does not cover the database the table is in.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class StartupCheck implements SmartInitializingSingleton {

	private final WorkflowInbox inbox;

	private final DataSource dataSource;

	private final TransactionTemplate transaction;

	public StartupCheck(WorkflowInbox inbox, DataSource dataSource, TransactionTemplate transaction) {
		this.inbox = inbox;
		this.dataSource = dataSource;
		this.transaction = transaction;
	}

	/** Runs after all beans exist, so after the application's own migrations. */
	@Override
	public void afterSingletonsInstantiated() {
		this.transaction.executeWithoutResult(status -> {
			// before the first query, which would connect the DataSource to any transaction
			if (this.transaction.getTransactionManager() instanceof ResourceTransactionManager
					&& !TransactionSynchronizationManager.hasResource(target(this.dataSource))) {
				throw new IllegalStateException("The application's main transaction manager does not work on its main"
						+ " DataSource, so the StagePost SDK could save a record twice. Mark the matching pair as"
						+ " @Primary");
			}
			this.inbox.checkTable();
		});
	}

	private static DataSource target(DataSource dataSource) {
		return (dataSource instanceof TransactionAwareDataSourceProxy proxy) ? proxy.getTargetDataSource() : dataSource;
	}

}
