package com.stagepost.server.web;

import java.util.List;

import com.stagepost.api.instance.AvailableAction;
import com.stagepost.api.instance.HistoryAction;
import com.stagepost.api.instance.HistoryRevision;
import com.stagepost.api.instance.HistoryVisit;
import com.stagepost.api.instance.InstanceDetails;
import com.stagepost.api.instance.InstanceHistory;
import com.stagepost.api.instance.InstanceSummary;
import com.stagepost.core.instance.InstanceRow;
import com.stagepost.core.instance.WorkflowInstance;
import com.stagepost.server.instance.InstanceForCaller;
import com.stagepost.server.instance.InstanceWithRevisions;
import com.stagepost.server.instance.ListedInstance;
import com.stagepost.server.instance.OpenedInstance;

/**
 * Turns the server's own objects into the answers of the REST API.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
final class Answers {

	private Answers() {
	}

	static InstanceDetails details(InstanceForCaller found) {
		OpenedInstance opened = found.opened();
		WorkflowInstance instance = opened.instance();
		List<AvailableAction> actions = found.actions()
			.stream()
			.map(offer -> new AvailableAction(offer.action().name(), offer.action().commentRequired(),
					offer.action().requires(), offer.action().people(), offer.peopleSoFar()))
			.toList();
		return new InstanceDetails(instance.id(), opened.definition().workflow(), instance.recordKey(),
				instance.status().name(), opened.current().state(), opened.current().visit(), instance.revision(),
				instance.starterId(), instance.pageUrl(), instance.errorCode(), instance.baseVersion(), opened.data(),
				instance.previousData(), actions, found.editableFields());
	}

	static InstanceHistory history(InstanceWithRevisions found) {
		OpenedInstance opened = found.opened();
		List<HistoryVisit> visits = opened.visits()
			.stream()
			.map(visit -> new HistoryVisit(visit.visit(), visit.state(), visit.enteredAt(), visit.leftAt(),
					opened.actions()
						.stream()
						.filter(action -> action.visit() == visit.visit())
						.map(action -> new HistoryAction(action.actorId(), action.action(), action.comment(),
								action.revision(), action.actedAt()))
						.toList()))
			.toList();
		List<HistoryRevision> revisions = found.revisions()
			.stream()
			.map(revision -> new HistoryRevision(revision.revision(), revision.state(), revision.changedBy(),
					revision.changedAt(), revision.data()))
			.toList();
		return new InstanceHistory(opened.instance().id(), visits, revisions);
	}

	static InstanceSummary summary(ListedInstance listed) {
		InstanceRow row = listed.row();
		return new InstanceSummary(row.id(), listed.workflow(), row.recordType(), row.recordKey(), row.status().name(),
				row.state(), row.visit(), row.starterId(), row.enteredAt());
	}

}
