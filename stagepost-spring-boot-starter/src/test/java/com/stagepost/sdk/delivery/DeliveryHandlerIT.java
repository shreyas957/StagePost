package com.stagepost.sdk.delivery;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import com.stagepost.api.event.Acknowledgement;
import com.stagepost.api.event.DeliverEvent;
import com.stagepost.api.event.DeliveryOutcome;
import com.stagepost.sdk.Databases;
import com.stagepost.sdk.handler.HandlerRegistry;
import com.stagepost.sdk.json.SdkJson;
import com.stagepost.sdk.receive.DeliveredRecord;
import com.stagepost.sdk.receive.OnDelivered;
import com.stagepost.sdk.receive.RecordChangedException;
import com.stagepost.sdk.retry.Pause;
import com.stagepost.sdk.retry.Retries;
import com.stagepost.sdk.retry.StoppingException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.context.support.GenericApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/**
 * Saving a delivery once, on a real PostgreSQL database.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Testcontainers
class DeliveryHandlerIT {

	@Container
	static final PostgreSQLContainer postgres = Databases.postgres();

	private static DataSource database;

	private static JdbcClient jdbc;

	private final Pause pause = new Pause();

	private final Lending lending = new Lending();

	private DeliveryHandler handler;

	@BeforeAll
	static void createTables() {
		database = Databases.connect(postgres);
		Databases.createTables(database);
		jdbc = JdbcClient.create(database);
	}

	@BeforeEach
	void setUp() {
		this.handler = handler(Duration.ofMillis(1));
	}

	private DeliveryHandler handler(Duration wait) {
		GenericApplicationContext context = new GenericApplicationContext();
		context.registerBean(Lending.class, () -> this.lending);
		context.registerBean(HandlerRegistry.class);
		context.refresh();
		return new DeliveryHandler(context.getBean(HandlerRegistry.class), new WorkflowInbox(jdbc),
				new TransactionTemplate(new JdbcTransactionManager(database)),
				new SdkJson(JsonMapper.builder().build()), new Retries(3, List.of(wait), this.pause));
	}

	@Test
	void savesTheRecordOnceHoweverOftenItArrives() {
		DeliverEvent event = event("loan", 1);
		for (int i = 0; i < 10; i++) {
			assertThat(this.handler.handle(event)).isEqualTo(saved(event));
		}
		assertThat(this.lending.calls).hasValue(1);
		assertThat(amounts(event)).containsExactly(new BigDecimal("620000.50"));
	}

	@Test
	void savesTheRecordOnceWhenItArrivesTwiceAtTheSameMoment() throws Exception {
		DeliverEvent event = event("loan", 1);
		this.lending.slow = true;
		CountDownLatch go = new CountDownLatch(1);
		try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
			List<Future<Acknowledgement>> results = List.of(threads.submit(() -> {
				go.await();
				return this.handler.handle(event);
			}), threads.submit(() -> {
				go.await();
				return this.handler.handle(event);
			}));
			go.countDown();
			for (Future<Acknowledgement> result : results) {
				assertThat(result.get(20, TimeUnit.SECONDS)).isEqualTo(saved(event));
			}
		}
		assertThat(this.lending.calls).hasValue(1);
		assertThat(amounts(event)).hasSize(1);
	}

	@Test
	void triesAgainAndKeepsNothingOfAFailedTry() {
		this.lending.failures = 2;
		DeliverEvent event = event("loan", 1);
		assertThat(this.handler.handle(event)).isEqualTo(saved(event));
		assertThat(this.lending.calls).hasValue(3);
		assertThat(amounts(event)).hasSize(1);
	}

	@Test
	void reportsFailedAfterFourTries() {
		this.lending.failures = Integer.MAX_VALUE;
		DeliverEvent event = event("loan", 1);
		assertThat(this.handler.handle(event)).isEqualTo(failed(event, "ILLEGAL_STATE"));
		assertThat(this.lending.calls).hasValue(4);
		assertThat(amounts(event)).isEmpty();

		// the same attempt again is not a new chance, the next attempt is
		assertThat(this.handler.handle(event)).isEqualTo(failed(event, "ILLEGAL_STATE"));
		assertThat(this.lending.calls).hasValue(4);
		this.lending.failures = 0;
		DeliverEvent retry = again(event, 2);
		assertThat(this.handler.handle(retry)).isEqualTo(saved(retry));
		assertThat(amounts(event)).hasSize(1);
	}

	@Test
	void anOldAttemptThatArrivesLateChangesNothing() {
		this.lending.failures = Integer.MAX_VALUE;
		DeliverEvent second = event("loan", 2);
		this.handler.handle(second);
		this.lending.failures = 0;
		assertThat(this.handler.handle(again(second, 1))).isEqualTo(failed(second, "ILLEGAL_STATE"));
		assertThat(amounts(second)).isEmpty();
	}

	@Test
	void aSavedRecordIsNotSavedAgainByARetry() {
		DeliverEvent event = event("loan", 1);
		this.handler.handle(event);
		DeliverEvent retry = again(event, 2);
		assertThat(this.handler.handle(retry)).isEqualTo(saved(retry));
		assertThat(this.lending.calls).hasValue(1);
	}

	@Test
	void aChangedRecordIsAConflictWithoutARetry() {
		DeliverEvent event = event("changed", 1);
		Acknowledgement conflict = new Acknowledgement(event.instanceId(), 1, DeliveryOutcome.CONFLICT, null);
		assertThat(this.handler.handle(event)).isEqualTo(conflict);
		assertThat(this.handler.handle(event)).isEqualTo(conflict);
		assertThat(this.lending.calls).hasValue(1);
		assertThat(amounts(event)).isEmpty();
	}

	@Test
	void aCheckedExceptionRollsBackToo() {
		DeliverEvent event = event("checked", 1);
		assertThat(this.handler.handle(event)).isEqualTo(failed(event, "IO"));
		assertThat(this.lending.calls).hasValue(4);
		assertThat(amounts(event)).isEmpty();
	}

	@Test
	void aFailureAtTheCommitIsAFailedSave() {
		DeliverEvent event = event("fails-at-commit", 1);
		assertThat(this.handler.handle(event).outcome()).isEqualTo(DeliveryOutcome.FAILED);
		assertThat(this.lending.calls).hasValue(4);
		assertThat(amounts(event)).isEmpty();
	}

	@Test
	void reportsAMissingMethodAndUnfittingDataWithoutRetrying() {
		DeliverEvent unknown = event("nobody-knows", 1);
		assertThat(this.handler.handle(unknown)).isEqualTo(failed(unknown, "NO_HANDLER"));
		DeliverEvent unfitting = new DeliverEvent(UUID.randomUUID(), UUID.randomUUID(), 1, "loan", "approved", "L",
				null, Map.of("amount", "a lot"));
		assertThat(this.handler.handle(unfitting)).isEqualTo(failed(unfitting, "BAD_DATA"));
		DeliverEvent empty = new DeliverEvent(UUID.randomUUID(), UUID.randomUUID(), 1, "loan", "approved", "L", null,
				null);
		assertThat(this.handler.handle(empty)).isEqualTo(failed(empty, "BAD_DATA"));
		assertThat(this.lending.calls).hasValue(0);
	}

	@Test
	void stopsWaitingWhenTheApplicationStops() {
		this.lending.failures = Integer.MAX_VALUE;
		DeliveryHandler patient = handler(Duration.ofMinutes(5));
		this.pause.stop();
		DeliverEvent event = event("loan", 1);
		assertThatExceptionOfType(StoppingException.class).isThrownBy(() -> patient.handle(event));
		assertThat(jdbc.sql("select count(*) from workflow_inbox where instance_id = ?")
			.param(event.instanceId())
			.query(Integer.class)
			.single()).isZero();
	}

	@Test
	void theStartupCheckFindsAMissingTableAndAWrongTransactionManager() {
		DataSource empty = Databases.connect(postgres);
		TransactionTemplate right = new TransactionTemplate(new DataSourceTransactionManager(database));
		new StartupCheck(new WorkflowInbox(jdbc), database, right).afterSingletonsInstantiated();
		assertThatIllegalStateException()
			.isThrownBy(() -> new StartupCheck(new WorkflowInbox(JdbcClient.create(empty)), empty, right)
				.afterSingletonsInstantiated())
			.withMessageContaining("@Primary");
		DriverManagerDataSource other = new DriverManagerDataSource(postgres.getJdbcUrl() + "&currentSchema=pg_catalog", postgres.getUsername(), postgres.getPassword());
		assertThatIllegalStateException()
			.isThrownBy(() -> new StartupCheck(new WorkflowInbox(JdbcClient.create(other)), other,
					new TransactionTemplate(new DataSourceTransactionManager(other))).afterSingletonsInstantiated())
			.withMessageContaining("stagepost/workflow_inbox.sql");
	}

	private static DeliverEvent event(String workflow, int attempt) {
		return new DeliverEvent(UUID.randomUUID(), UUID.randomUUID(), attempt, workflow, "approved",
				"LOAN-" + UUID.randomUUID(), null, Map.of("amount", new BigDecimal("620000.50")));
	}

	private static DeliverEvent again(DeliverEvent event, int attempt) {
		return new DeliverEvent(UUID.randomUUID(), event.instanceId(), attempt, event.workflow(), event.endState(),
				event.recordKey(), null, event.data());
	}

	private static Acknowledgement saved(DeliverEvent event) {
		return new Acknowledgement(event.instanceId(), event.attempt(), DeliveryOutcome.SAVED, null);
	}

	private static Acknowledgement failed(DeliverEvent event, String code) {
		return new Acknowledgement(event.instanceId(), event.attempt(), DeliveryOutcome.FAILED, code);
	}

	private static List<BigDecimal> amounts(DeliverEvent event) {
		return jdbc.sql("select amount from loan where reference = ?")
			.param(event.recordKey())
			.query(BigDecimal.class)
			.list();
	}

	record Loan(BigDecimal amount) {
	}

	static class Lending {

		final AtomicInteger calls = new AtomicInteger();

		volatile int failures;

		volatile boolean slow;

		@OnDelivered("loan")
		void save(DeliveredRecord<Loan> result) throws InterruptedException {
			insert(result);
			if (this.slow) {
				Thread.sleep(500);
			}
			if (this.calls.get() <= this.failures) {
				throw new IllegalStateException("customer data");
			}
		}

		@OnDelivered("changed")
		void changed(DeliveredRecord<Loan> result) {
			insert(result);
			throw new RecordChangedException();
		}

		@OnDelivered("checked")
		void checked(DeliveredRecord<Loan> result) throws IOException {
			insert(result);
			throw new IOException("customer data");
		}

		@OnDelivered("fails-at-commit")
		void failsAtCommit(DeliveredRecord<Loan> result) {
			insert(result);
			jdbc.sql("update loan set customer = 999 where reference = ?").param(result.recordKey()).update();
		}

		private void insert(DeliveredRecord<Loan> result) {
			this.calls.incrementAndGet();
			jdbc.sql("insert into loan (reference, amount) values (?, ?)")
				.param(result.recordKey())
				.param(result.data().amount())
				.update();
		}

	}

}
