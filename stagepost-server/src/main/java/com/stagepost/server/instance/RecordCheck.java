package com.stagepost.server.instance;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.stagepost.api.ErrorCode;
import com.stagepost.server.error.RequestRefusedException;
import com.stagepost.server.json.Json;
import com.stagepost.server.sql.Texts;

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

	/** Written out in full, 1e999999 would need a megabyte. JSON readers also stop at 1000 digits. */
	private static final int MAX_DIGITS = 1000;

	private final Json json;

	private final long maxBytes;

	RecordCheck(Json json, RecordSettings settings) {
		this.json = json;
		this.maxBytes = settings.maxSize().toBytes();
	}

	/** Call {@link #values} first, because this writes numbers out in full. */
	void size(Map<String, Object> data, String name) {
		if (json.sizeInBytes(data) > maxBytes) {
			throw new RequestRefusedException(ErrorCode.DATA_TOO_LARGE,
					name + " is larger than " + maxBytes / 1024 + " KB");
		}
	}

	void values(Map<String, Object> data) {
		List<String> wrong = data.entrySet()
			.stream()
			.filter(field -> !Texts.canBeStored(field.getKey()) || !canBeStored(field.getValue()))
			.map(field -> Texts.canBeStored(field.getKey()) ? field.getKey() : "a field name")
			.sorted()
			.toList();
		if (!wrong.isEmpty()) {
			throw new RequestRefusedException(ErrorCode.INVALID_DATA,
					"These fields contain characters or numbers that cannot be stored: " + String.join(", ", wrong),
					Map.of("fields", wrong));
		}
	}

	void text(String value, String name) {
		if (value != null && !Texts.canBeStored(value)) {
			throw new RequestRefusedException(ErrorCode.INVALID_DATA, name + " contains characters that cannot be stored");
		}
	}

	private static boolean canBeStored(Object value) {
		if (value instanceof String text) {
			return Texts.canBeStored(text);
		}
		if (value instanceof BigDecimal number) {
			long whole = Math.max((long) number.precision() - number.scale(), 1);
			return whole + Math.max(number.scale(), 0) <= MAX_DIGITS;
		}
		if (value instanceof List<?> list) {
			return list.stream().allMatch(RecordCheck::canBeStored);
		}
		if (value instanceof Map<?, ?> map) {
			return map.entrySet().stream().allMatch(e -> Texts.canBeStored((String) e.getKey()) && canBeStored(e.getValue()));
		}
		return true;
	}

}
