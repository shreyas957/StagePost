package com.stagepost.server.page;

import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import com.stagepost.core.client.ClientService;
import com.stagepost.core.instance.InstanceRevision;
import com.stagepost.core.instance.StateAction;
import com.stagepost.core.instance.StateVisit;
import com.stagepost.core.instance.WorkflowInstance;
import com.stagepost.engine.definition.FieldDefinition;
import com.stagepost.engine.move.OfferedAction;
import com.stagepost.server.instance.InstanceForCaller;
import com.stagepost.server.instance.InstanceWithRevisions;
import com.stagepost.server.instance.OpenedInstance;

/**
 * Everything the record page shows, made from the workflow file and the record, so a new workflow needs
 * no new page.
 *
 * <p>Created: 2026-12-29
 *
 * @param comparing whether the record changes something that exists, so old and new stand side by side
 * @param pageUrl the team's own page, or null if there is none that can be trusted
 * @author Shreyas
 * @since 0.0.1
 */
record RecordView(UUID id, String workflow, String recordType, String recordKey, String status, String state, int visit,
		int revision, String starter, String errorCode, String pageUrl, boolean comparing, List<ShownField> fields,
		List<OfferedAction> actions, List<ShownVisit> history, boolean canCancel, boolean canRetry, boolean canClose) {

	/** @param form what the person sent before a refusal, or null */
	static RecordView of(InstanceForCaller found, InstanceWithRevisions history, String personId, RecordForm form) {
		OpenedInstance opened = found.opened();
		WorkflowInstance instance = opened.instance();
		return new RecordView(instance.id(), opened.definition().workflow(), instance.recordType(), instance.recordKey(),
				instance.status().name(), opened.current().state(), opened.current().visit(), instance.revision(),
				ListedRecord.person(instance.starterId(), personId), instance.errorCode(),
				trusted(instance.pageUrl(), opened.client()), instance.previousData() != null, fields(found, form),
				found.actions(), visits(opened, history.revisions(), personId), found.canCancel(), found.canRetry(),
				found.canClose());
	}

	private static List<ShownField> fields(InstanceForCaller found, RecordForm form) {
		OpenedInstance opened = found.opened();
		Map<String, Object> before = opened.instance().previousData();
		Map<String, Object> now = opened.data();
		Set<String> names = new LinkedHashSet<>(opened.definition().fields().keySet());
		names.addAll(now.keySet());
		if (before != null) {
			names.addAll(before.keySet());
		}
		List<ShownField> fields = new ArrayList<>();
		for (String name : names) {
			FieldDefinition field = opened.definition().fields().get(name);
			String input = found.editableFields().contains(name) ? field.type().name() : null;
			String text = text(now.get(name));
			String entered = (form != null && form.fields().get(name) != null) ? form.fields().get(name) : text;
			List<String> neededFor = found.actions()
				.stream()
				.filter(offer -> offer.action().requires().contains(name))
				.map(offer -> offer.action().name())
				.toList();
			fields.add(new ShownField(name, field != null && field.masked(),
					(before != null) ? text(before.get(name)) : null, text,
					before != null && !same(before.get(name), now.get(name)), input, entered, neededFor));
		}
		return fields;
	}

	private static List<ShownVisit> visits(OpenedInstance opened, List<InstanceRevision> revisions, String personId) {
		List<ShownVisit> visits = new ArrayList<>();
		int revision = 1;
		for (StateVisit visit : opened.visits()) {
			List<ShownVisit.Step> steps = new ArrayList<>();
			for (StateAction action : opened.actions()) {
				if (action.visit() == visit.visit()) {
					steps.add(new ShownVisit.Step(ListedRecord.person(action.actorId(), personId), action.action(),
							action.comment(), Shown.time(action.actedAt()),
							changes(opened, revisions, revision, action.revision())));
					revision = action.revision();
				}
			}
			visits.add(new ShownVisit(visit.visit(), visit.state(), Shown.time(visit.enteredAt()), steps));
		}
		return visits;
	}

	/** Revisions count from 1 without gaps. */
	private static List<ShownField> changes(OpenedInstance opened, List<InstanceRevision> revisions, int from, int to) {
		if (from == to) {
			return List.of();
		}
		Map<String, Object> before = revisions.get(from - 1).data();
		Map<String, Object> after = revisions.get(to - 1).data();
		Set<String> names = new LinkedHashSet<>(before.keySet());
		names.addAll(after.keySet());
		return names.stream().filter(name -> !same(before.get(name), after.get(name))).map(name -> {
			FieldDefinition field = opened.definition().fields().get(name);
			return new ShownField(name, field != null && field.masked(), text(before.get(name)), text(after.get(name)),
					true, null, null, List.of());
		}).toList();
	}

	/** The amount 10 is the same as 10.0. */
	private static boolean same(Object one, Object other) {
		if (one instanceof Number && other instanceof Number) {
			return new BigDecimal(one.toString()).compareTo(new BigDecimal(other.toString())) == 0;
		}
		return Objects.equals(one, other);
	}

	private static String text(Object value) {
		return switch (value) {
			case null -> "";
			case BigDecimal number -> number.toPlainString();
			default -> value.toString();
		};
	}

	/** It was checked at the start already. This also covers a host that changed since. */
	private static String trusted(String pageUrl, ClientService client) {
		if (pageUrl == null || client.pageUrlHost() == null) {
			return null;
		}
		URI uri = URI.create(pageUrl);
		return "https".equalsIgnoreCase(uri.getScheme()) && client.pageUrlHost().equalsIgnoreCase(uri.getRawAuthority())
				? pageUrl : null;
	}

	/** Leaves out the record, so that it cannot end up in a log. */
	@Override
	public String toString() {
		return "RecordView[" + id + "]";
	}

}
