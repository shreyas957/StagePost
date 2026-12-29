package com.stagepost.team;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import com.stagepost.sdk.receive.DeliveredRecord;
import com.stagepost.sdk.receive.EndedEvent;
import com.stagepost.sdk.receive.OnDelivered;
import com.stagepost.sdk.receive.OnEnded;
import com.stagepost.sdk.receive.OnState;
import com.stagepost.sdk.receive.RecordChangedException;
import com.stagepost.sdk.receive.StateEvent;
import com.stagepost.sdk.start.WorkflowStart;
import com.stagepost.sdk.start.Workflows;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * What a team writes: one call to start a workflow and one method to save the finished record. The loan
 * table deliberately accepts the same loan twice, so that a test would notice a second save.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class TeamRecords {

	private final JdbcClient jdbc;

	private final Workflows workflows;

	private final boolean dieAfterCommit;

	private final AtomicInteger failures = new AtomicInteger();

	private final List<String> heard = new CopyOnWriteArrayList<>();

	TeamRecords(JdbcClient jdbc, Workflows workflows, boolean dieAfterCommit) {
		this.jdbc = jdbc;
		this.workflows = workflows;
		this.dieAfterCommit = dieAfterCommit;
	}

	public UUID apply(String reference, Loan loan, String officer) {
		return workflows.start(WorkflowStart.of("loan-application").recordKey(reference).data(loan).starterId(officer))
			.instanceId();
	}

	/** Started by whoever is signed in. */
	public UUID apply(String reference, Loan loan) {
		return workflows.start(WorkflowStart.of("loan-application").recordKey(reference).data(loan)).instanceId();
	}

	public UUID change(String id, Beneficiary proposed, String clerk) {
		Beneficiary current = beneficiary(id);
		int version = jdbc.sql("select version from beneficiary where id = :id").param("id", id).query(Integer.class)
			.single();
		return workflows.start(WorkflowStart.of("beneficiary-change")
			.recordKey(id)
			.changing(current, version)
			.data(proposed)
			.starterId(clerk)).instanceId();
	}

	@OnDelivered("loan-application")
	public void save(DeliveredRecord<Loan> result) {
		Loan loan = result.data();
		jdbc.sql("insert into loan (reference, amount, risk_score) values (:reference, :amount, :riskScore)")
			.param("reference", result.recordKey())
			.param("amount", loan.amount())
			.param("riskScore", loan.riskScore())
			.update();
		if (failures.getAndUpdate(left -> Math.max(left - 1, 0)) > 0) {
			throw new IllegalStateException("The save fails on purpose");
		}
		if (dieAfterCommit) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

				@Override
				public void afterCommit() {
					Runtime.getRuntime().halt(1);
				}

			});
		}
	}

	@OnDelivered("beneficiary-change")
	public void saveBeneficiary(DeliveredRecord<Beneficiary> result) {
		int rows = jdbc.sql("""
				update beneficiary set name = :name, iban = :iban, version = version + 1
				where id = :id and version = :version
				""")
			.param("name", result.data().name())
			.param("iban", result.data().iban())
			.param("id", result.recordKey())
			.param("version", Integer.valueOf(result.baseVersion()))
			.update();
		if (rows == 0) {
			throw new RecordChangedException();
		}
	}

	@OnState("loan-application")
	public void entered(StateEvent event) {
		heard.add(event.recordKey() + " " + event.state());
	}

	@OnEnded("loan-application")
	public void ended(EndedEvent event) {
		heard.add(event.recordKey() + " " + event.status() + " " + event.endState());
	}

	public void failNextSaves(int times) {
		failures.set(times);
	}

	/** States and ends the team was told about. */
	public List<String> heard() {
		return heard;
	}

	public int savedLoans(String reference) {
		return jdbc.sql("select count(*) from loan where reference = :reference").param("reference", reference)
			.query(Integer.class).single();
	}

	public Beneficiary beneficiary(String id) {
		return jdbc.sql("select name, iban from beneficiary where id = :id").param("id", id).query(Beneficiary.class)
			.single();
	}

	/** Someone changes the beneficiary without a workflow. */
	public void overwrite(String id, Beneficiary beneficiary) {
		jdbc.sql("""
				insert into beneficiary (id, name, iban, version) values (:id, :name, :iban, 1)
				on conflict (id) do update set name = :name, iban = :iban, version = beneficiary.version + 1
				""").param("id", id).param("name", beneficiary.name()).param("iban", beneficiary.iban()).update();
	}

}
