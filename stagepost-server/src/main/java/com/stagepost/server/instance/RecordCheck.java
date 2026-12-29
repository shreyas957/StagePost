package com.stagepost.server.instance;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.stagepost.api.ErrorCode;
import com.stagepost.server.error.RequestRefusedException;
import com.stagepost.server.json.Json;

import org.springframework.stereotype.Component;

/**
 * Refuses records that could not be stored: too large, or with values PostgreSQL does not accept.
 * Whether a record fits the workflow is checked by the engine.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component
class RecordCheck {

	/** Written out in full, 1e999999 would need a megabyte. */
	private static final int MAX_DIGITS = 1000;

	private final Json json;

	private final long maxBytes;

	RecordCheck(Json json, RecordSettings settings) {
		this.json = json;
		this.maxBytes = settings.maxSize().toBytes();
	}

	void size(Map<String, Object> data, String name) {
		if (json.sizeInBytes(data) > maxBytes) {
			throw new RequestRefusedException(ErrorCode.DATA_TOO_LARGE,
					name + " is larger than " + maxBytes / 1024 + " KB");
		}
	}

	void values(Map<String, Object> data) {
		List<String> wrong = data.entrySet()
			.stream()
			.filter(field -> !isText(field.getKey()) || !canBeStored(field.getValue()))
			.map(field -> isText(field.getKey()) ? field.getKey() : "a field name")
			.sorted()
			.toList();
		if (!wrong.isEmpty()) {
			throw new RequestRefusedException(ErrorCode.INVALID_DATA,
					"These fields contain characters or numbers that cannot be stored: " + String.join(", ", wrong),
					Map.of("fields", wrong));
		}
	}

	void text(String value, String name) {
		if (value != null && !isText(value)) {
			throw new RequestRefusedException(ErrorCode.INVALID_DATA, name + " contains characters that cannot be stored");
		}
	}

	private static boolean canBeStored(Object value) {
		if (value instanceof String text) {
			return isText(text);
		}
		if (value instanceof BigDecimal number) {
			return Math.abs((long) number.scale()) <= MAX_DIGITS && number.precision() <= MAX_DIGITS;
		}
		if (value instanceof List<?> list) {
			return list.stream().allMatch(RecordCheck::canBeStored);
		}
		if (value instanceof Map<?, ?> map) {
			return map.entrySet().stream().allMatch(e -> isText((String) e.getKey()) && canBeStored(e.getValue()));
		}
		return true;
	}

	/** PostgreSQL refuses the character 0 and halves of surrogate pairs. */
	private static boolean isText(String text) {
		return text.codePoints().noneMatch(c -> c == 0 || c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE);
	}

}
