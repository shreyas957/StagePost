package com.stagepost.engine.condition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import com.stagepost.core.ActorType;
import com.stagepost.engine.move.Starter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * What conditions can do, and what they must never do.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class ConditionEvaluatorTests {

	private final ConditionEvaluator conditions = new ConditionEvaluator();

	private final Map<String, Object> record = new LinkedHashMap<>(Map.of("amount", new BigDecimal("620000.10"), "level", 5,
			"country", "SG", "urgent", true, "neededBy", "2026-12-29", "name", "a".repeat(60) + "b", "huge",
			new BigDecimal("1e999999999"), "size", 3));

	@ParameterizedTest
	@ValueSource(strings = { "record.amount > 500000 || record.level > 70", "record.amount == 620000.10",
			"record.amount + 0.2 == 620000.3", "record.level / 2 == 2.5", "record.level % 2 == 1",
			"record.level =~ [1, 2, 5]", "record.level !~ [1, 2]", "record.country =~ ['SG', 'IN']", "record.country == 'SG'",
			"record.country != \"IN\"", "!(record.country == 'IN')", "not (record.level lt 5) and record.level ge 5",
			"record.urgent", "record.urgent && record.level >= 5", "record.neededBy > '2026-09-30'",
			"size(record.country) == 2", "!empty(record.country)", "record.size == 3", "previous.level < record.level",
			"starter.id == 'user-1'", "starter.type == 'PERSON'", "record.country != 'what?; `x` // \\'y'",
			"record.huge > record.amount",
			"record.amount < 1e6", "record.country != '1e999'" })
	void isTrue(String condition) {
		assertTrue(test(condition));
	}

	@Test
	void isFalse() {
		assertFalse(test("record.level > 5"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "record.clear()", "record.country.repeat(1000000000)", "record.country.length() == 2",
			"record.getClass() == 1", "record.class == 1", "record.country.class == 1", "''.class == 1",
			"new('java.io.File', 'x') == 1", "new java.io.File('x') == 1", "record.level = 6", "record.level += 1",
			"level = 5", "var x = 5", "while (true) {}", "for (x : [1]) { true }", "if (true) { true }", "x -> true",
			"function(x) { true }", "true; true", "record.name =~ '(a|aa)+\\\\1b'", "record.name =~ ~/a+b/",
			"record.name !~ 'a+'", "record.country =^ 'S'", "record.country =$ 'G'", "record.country == `${record.name}`",
			"record.level > 1 ? true : false", "record.level ?? true", "size(1..5) == 5", "(record.level & 1) == 1",
			"(record.level | 1) == 5", "1 << 3 == 8", "record == previous", "record.level.other == 1", "level == 5",
			"starter.name == 'x'", "record[starter.id] == 5", "record.level > 1 // comment", "record.level /* */ > 1",
			"@silent record.urgent", "#pragma x 1", "" })
	void refuses(String condition) {
		assertThrows(ConditionException.class, () -> test(condition));
	}

	@ParameterizedTest
	@ValueSource(strings = { "record.level", "record.country", "1", "[true]", "record.country && true", "record.level || true",
			"!record.country", "record.country > 5", "record.level / 0 == 1" })
	void refusesWhatIsNotTrueOrFalse(String condition) {
		assertThrows(ConditionException.class, () -> test(condition));
	}

	@ParameterizedTest
	@ValueSource(strings = { "record.missing != 5", "record.urgent || record.missing", "empty(record.missing)",
			"previous.amount > 5", "record.nothing == null" })
	void refusesFieldWithoutValue(String condition) {
		record.put("nothing", null);

		String message = assertThrows(ConditionException.class, () -> test(condition)).getMessage();

		assertTrue(message.endsWith("has no value"), message);
	}

	@Test
	void refusesPreviousWhenThereIsNone() {
		assertThrows(ConditionException.class,
				() -> conditions.test("previous.level == 4", record, null, new Starter("user-1", ActorType.PERSON)));
	}

	@Test
	void allows500CharactersButNot501() {
		assertTrue(test("record.urgent" + " ".repeat(487)));
		assertThrows(ConditionException.class, () -> test("record.urgent" + " ".repeat(488)));
	}

	@ParameterizedTest
	@ValueSource(strings = { "record.huge + 1 > 1", "record.huge % 7 >= 0", "7 % record.huge > 0", "record.huge / 3 > 1",
			"1 / record.huge < 1", "record.huge * record.huge > 1", "record.huge - 1 == record.huge", "-record.huge < 1",
			"record.huge == 1", "record.huge == 'a'", "record.huge =~ [1, 2]", "record.huge == true",
			"size(record.huge) == 1", "empty(record.huge)", "record.huge > 1.5", "1e999999999B % 7B > 0",
			"record.country + record.huge == 'x'", "++ 1e999999999B .null", "++ 1.5E+999999999 .null" })
	void hugeNumberDoesNotBlockTheService(String condition) {
		assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
			try {
				test(condition);
			}
			catch (ConditionException ex) {
				// Refusing is fine; taking for ever is not
			}
		});
	}

	@Test
	void neverChangesTheRecordOrShowsItsValues() {
		Map<String, Object> before = new LinkedHashMap<>(record);

		String message = assertThrows(ConditionException.class, () -> test("record.country > 5")).getMessage();

		assertFalse(message.contains("SG"));
		assertEquals(before, record);
	}

	private boolean test(String condition) {
		return conditions.test(condition, record, Map.of("level", 4), new Starter("user-1", ActorType.PERSON));
	}

	/** Blank text counts as missing everywhere, so also here. */
	@ParameterizedTest
	@ValueSource(strings = { "record.note != 'x'", "previous.note == ' '" })
	void refusesBlankText(String condition) {
		record.put("note", " ");

		String message = assertThrows(ConditionException.class,
				() -> conditions.test(condition, record, record, new Starter("user-1", ActorType.PERSON)))
			.getMessage();

		assertTrue(message.endsWith("has no value"), message);
	}

}
