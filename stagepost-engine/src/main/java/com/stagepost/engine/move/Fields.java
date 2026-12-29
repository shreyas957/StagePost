package com.stagepost.engine.move;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.stagepost.engine.definition.FieldDefinition;
import com.stagepost.engine.definition.FieldType;
import com.stagepost.engine.definition.WorkflowDefinition;

/**
 * Checks the values of a record against the workflow's {@code fields}.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public final class Fields {

	private Fields() {
	}

	/** Blank text counts as no value. */
	public static boolean hasValue(Object value) {
		return value != null && !(value instanceof String text && text.isBlank());
	}

	/** The names among these fields that have no value in the record. */
	public static List<String> withoutValue(Collection<String> names, Map<String, Object> data) {
		return names.stream().filter(name -> !hasValue(data.get(name))).toList();
	}

	public static List<String> required(WorkflowDefinition definition) {
		return definition.fields().values().stream().filter(FieldDefinition::required).map(FieldDefinition::name).toList();
	}

	/** The names of declared fields whose value has the wrong type. A field without a value is fine here. */
	public static List<String> wrongType(WorkflowDefinition definition, Map<String, Object> data) {
		return definition.fields()
			.values()
			.stream()
			.filter(field -> data.get(field.name()) != null && !fits(field.type(), data.get(field.name())))
			.map(FieldDefinition::name)
			.toList();
	}

	public static boolean isNumber(Number number) {
		return !(number instanceof Double || number instanceof Float) || Double.isFinite(number.doubleValue());
	}

	/** Numbers are compared by value, so 10 is the same as 10.0. */
	public static boolean same(Object left, Object right) {
		if (left instanceof Number a && right instanceof Number b && isNumber(a) && isNumber(b)) {
			return new BigDecimal(a.toString()).compareTo(new BigDecimal(b.toString())) == 0;
		}
		return Objects.equals(left, right);
	}

	private static boolean fits(FieldType type, Object value) {
		return switch (type) {
			case STRING -> value instanceof String;
			case NUMBER -> value instanceof Number number && isNumber(number);
			case BOOLEAN -> value instanceof Boolean;
			case DATE -> value instanceof String text && isDate(text);
		};
	}

	private static boolean isDate(String text) {
		try {
			// Java also reads years with more than 4 digits, which would not compare correctly as text
			return text.length() == 10 && LocalDate.parse(text) != null;
		}
		catch (DateTimeParseException ex) {
			return false;
		}
	}

}
