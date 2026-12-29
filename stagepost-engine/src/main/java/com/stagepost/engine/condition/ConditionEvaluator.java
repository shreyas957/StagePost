package com.stagepost.engine.condition;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.stagepost.engine.move.Fields;
import com.stagepost.engine.move.Starter;
import org.apache.commons.jexl3.JexlBuilder;
import org.apache.commons.jexl3.JexlEngine;
import org.apache.commons.jexl3.JexlException;
import org.apache.commons.jexl3.JexlExpression;
import org.apache.commons.jexl3.JexlFeatures;
import org.apache.commons.jexl3.JexlScript;
import org.apache.commons.jexl3.MapContext;
import org.apache.commons.jexl3.introspection.JexlPermissions;

/**
 * Runs the conditions of {@code CHOICE} states. The only class that uses JEXL. Conditions come from many
 * teams, so everything that is not needed is switched off; see "Conditions" in docs/architecture/engine.md.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class ConditionEvaluator {

	static final int MAX_LENGTH = 500;

	/** Text between quotes, with escaped quotes inside. */
	private static final Pattern TEXT = Pattern.compile("'(?:\\\\.|[^'\\\\])*'|\"(?:\\\\.|[^\"\\\\])*\"", Pattern.DOTALL);

	/** A number, not a name such as {@code size1e100}. */
	private static final Pattern HUGE_NUMBER = Pattern.compile("(?<![\\p{L}\\p{N}_])[0-9][0-9.]*[eE][+-]?[0-9]{3}");

	private static final Set<String> STARTER_PROPERTIES = Set.of("id", "type");

	private final JexlEngine jexl = new JexlBuilder()
		.features(new JexlFeatures().script(false)
			.loops(false)
			.lambda(false)
			.localVar(false)
			.sideEffect(false)
			.sideEffectGlobal(false)
			.newInstance(false)
			.methodCall(false)
			.annotation(false)
			.pragma(false))
		.permissions(JexlPermissions.NONE.compose("java.util { +LinkedHashMap{} }"))
		.arithmetic(new ConditionArithmetic(true))
		.strict(true)
		.silent(false)
		.safe(false)
		.create();

	/**
	 * @param previous the record before the change, or null if there is none
	 * @throws ConditionException if the condition is not allowed, reads a field without a value, or does not
	 * give true or false
	 */
	public boolean test(String condition, Map<String, Object> record, Map<String, Object> previous, Starter starter) {
		JexlExpression expression = parse(condition);
		Map<String, Map<String, Object>> data = Map.of("record", copy(record), "previous",
				copy(previous == null ? Map.of() : previous), "starter", starterData(starter));
		for (List<String> name : names(expression)) {
			if (!Fields.hasValue(data.get(name.get(0)).get(name.get(1)))) {
				throw new ConditionException(String.join(".", name) + " has no value");
			}
		}
		Object result;
		try {
			result = expression.evaluate(new MapContext(new LinkedHashMap<>(data)));
		}
		catch (JexlException | ArithmeticException ex) {
			// JEXL's message can contain record data, so it is left out
			throw new ConditionException("the condition cannot be calculated with these values");
		}
		if (result instanceof Boolean answer) {
			return answer;
		}
		throw new ConditionException("the condition does not give true or false");
	}

	/**
	 * The fields a condition reads from {@code record} or {@code previous}.
	 *
	 * @throws ConditionException if the condition is not allowed
	 */
	public Set<String> fields(String condition) {
		Set<String> fields = new LinkedHashSet<>();
		for (List<String> name : names(parse(condition))) {
			if (!name.get(0).equals("starter")) {
				fields.add(name.get(1));
			}
		}
		return fields;
	}

	private JexlExpression parse(String condition) {
		if (condition.length() > MAX_LENGTH) {
			throw new ConditionException("the condition is longer than " + MAX_LENGTH + " characters");
		}
		refuseOtherSyntax(condition);
		refuseHugeNumbers(condition);
		try {
			return jexl.createExpression(condition);
		}
		catch (JexlException ex) {
			throw new ConditionException("the condition has a syntax error or uses something not allowed");
		}
	}

	/** Refuses what JEXL's own settings cannot switch off, such as {@code ? :}, templates, comments and regular expressions. */
	private static void refuseOtherSyntax(String condition) {
		char quote = 0;
		for (int i = 0; i < condition.length(); i++) {
			char c = condition.charAt(i);
			char next = i + 1 < condition.length() ? condition.charAt(i + 1) : 0;
			if (quote != 0) {
				if (c == '\\') {
					i++;
				}
				else if (c == quote) {
					quote = 0;
				}
			}
			else if (c == '\'' || c == '"') {
				quote = c;
			}
			else if (!Character.isLetterOrDigit(c) && !Character.isWhitespace(c) && "_.()[]<>=!&|+-*/%,~".indexOf(c) < 0
					|| c == '/' && (next == '/' || next == '*') || c == '~' && next == '/') {
				throw new ConditionException("the condition uses '" + c + "' in a way that is not allowed");
			}
		}
	}

	/**
	 * For an error message, JEXL writes a number such as 1e999999999 out in full, which can use up the memory
	 * of the whole service.
	 */
	private static void refuseHugeNumbers(String condition) {
		if (HUGE_NUMBER.matcher(TEXT.matcher(condition).replaceAll("''")).find()) {
			throw new ConditionException("the condition has a number with more than two digits after 'e'");
		}
	}

	/** Every name the condition reads, such as [record, amount]. */
	private static Set<List<String>> names(JexlExpression expression) {
		Set<List<String>> names = ((JexlScript) expression).getVariables();
		for (List<String> name : names) {
			boolean known = name.size() == 2 && switch (name.get(0)) {
				case "record", "previous" -> true;
				case "starter" -> STARTER_PROPERTIES.contains(name.get(1));
				default -> false;
			};
			if (!known) {
				throw new ConditionException("the condition reads " + String.join(".", name)
						+ ", but only record.<field>, previous.<field>, starter.id and starter.type exist");
			}
		}
		return names;
	}

	/** Conditions never see the original map. As BigDecimal, 5 / 2 is 2.5 and amounts stay exact. */
	private static Map<String, Object> copy(Map<String, Object> data) {
		Map<String, Object> copy = new LinkedHashMap<>();
		data.forEach((name, value) -> copy.put(name,
				value instanceof Number number && Fields.isNumber(number) ? new BigDecimal(number.toString()) : value));
		return copy;
	}

	private static Map<String, Object> starterData(Starter starter) {
		Map<String, Object> data = new LinkedHashMap<>();
		data.put("id", starter.id());
		data.put("type", starter.type().name());
		return data;
	}

}
