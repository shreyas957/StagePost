package com.stagepost.server.page;

import java.util.UUID;

import com.stagepost.core.instance.InstanceStatus;
import com.stagepost.server.instance.ListedInstance;

/**
 * One line of a list. Never holds record data.
 *
 * <p>Created: 2026-12-29
 *
 * @param since how long the record has been in its state
 * @author Shreyas
 * @since 0.0.1
 */
record ListedRecord(UUID id, String workflow, String recordType, String recordKey, String state, String status,
		String errorCode, String starter, String since, boolean running) {

	static ListedRecord of(ListedInstance listed, String personId) {
		var row = listed.row();
		return new ListedRecord(row.id(), listed.workflow(), row.recordType(), row.recordKey(), row.state(),
				row.status().name(), row.errorCode(), person(row.starterId(), personId), Shown.since(row.enteredAt()),
				row.status() == InstanceStatus.RUNNING);
	}

	/** StagePost knows people only by their ID. */
	static String person(String id, String personId) {
		return personId.equals(id) ? "You" : id;
	}

}
