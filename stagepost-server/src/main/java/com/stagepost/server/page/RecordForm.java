package com.stagepost.server.page;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.stagepost.api.ErrorCode;
import com.stagepost.engine.definition.FieldType;
import com.stagepost.server.error.RequestRefusedException;
import com.stagepost.server.instance.InstanceForCaller;

/**
 * What a person sent from the record page. The page sends every input, so this finds out what changed.
 *
 * <p>Created: 2026-12-29
 *
 * @param visit the visit the page showed
 * @param revision the data the page showed
 * @param fields the inputs by field name
 * @author Shreyas
 * @since 0.0.1
 */
record RecordForm(int visit, int revision, String action, String comment, Map<String, String> fields) {

	/** Whether the page showed what is still there. Then what the person typed still fits. */
	boolean fits(InstanceForCaller found) {
		return visit == found.opened().current().visit() && revision == found.opened().instance().revision();
	}

	/** The changed fields with values of the right type. An emptied input clears its field. */
	Map<String, Object> changes(InstanceForCaller found) {
		Map<String, Object> changes = new HashMap<>();
		for (String name : found.editableFields()) {
			String entered = fields.get(name);
			if (entered == null) {
				continue;
			}
			FieldType type = found.opened().definition().fields().get(name).type();
			Object current = found.opened().data().get(name);
			Object value = value(name, type, entered);
			if (!same(value, current)) {
				changes.put(name, value);
			}
		}
		return changes;
	}

	private static Object value(String name, FieldType type, String entered) {
		if (type == FieldType.STRING) {
			// Browsers send every line break as \r\n
			return entered.isEmpty() ? null : entered.replace("\r\n", "\n");
		}
		String text = entered.strip();
		if (text.isEmpty()) {
			return null;
		}
		return switch (type) {
			case NUMBER -> number(name, text);
			case BOOLEAN -> Boolean.valueOf(text);
			default -> text;
		};
	}

	private static BigDecimal number(String name, String text) {
		try {
			return new BigDecimal(text);
		}
		catch (NumberFormatException ex) {
			throw new RequestRefusedException(ErrorCode.INVALID_DATA, name + " must be a number such as 1250.50",
					Map.of("fields", List.of(name)));
		}
	}

	private static boolean same(Object value, Object current) {
		if (value instanceof BigDecimal number && current instanceof Number) {
			return number.compareTo(new BigDecimal(current.toString())) == 0;
		}
		if (value instanceof String text && current instanceof String before) {
			return text.equals(before.replace("\r\n", "\n"));
		}
		return Objects.equals(value, current) || (value == null && "".equals(current));
	}

	/** Leaves out what was typed, so that it cannot end up in a log. */
	@Override
	public String toString() {
		return "RecordForm[visit=" + visit + ", action=" + action + "]";
	}

}
