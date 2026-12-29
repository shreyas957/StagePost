package com.stagepost.sdk.json;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Two sets of JSON rules: StagePost's own messages always look the same, while the record inside follows
 * the application's Jackson settings. Amounts are read as {@code BigDecimal} and stay exact.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class SdkJson {

	private static final TypeReference<Map<String, Object>> RECORD = new TypeReference<>() {
	};

	private final JsonMapper messages = exact(JsonMapper.builder().build());

	private final JsonMapper records;

	/**
	 * @param applicationMapper the application's own mapper
	 */
	public SdkJson(JsonMapper applicationMapper) {
		this.records = exact(applicationMapper);
	}

	public byte[] write(Object message) {
		return this.messages.writeValueAsBytes(message);
	}

	public String writeText(Object message) {
		return new String(write(message), StandardCharsets.UTF_8);
	}

	public <T> T read(byte[] message, Class<T> type) {
		return this.messages.readValue(message, type);
	}

	public JsonNode readTree(String message) {
		return this.messages.readTree(message);
	}

	public <T> T read(JsonNode message, Class<T> type) {
		return this.messages.treeToValue(message, type);
	}

	/** An empty object if the text is not JSON, such as an HTML error page. */
	public JsonNode readTreeOrEmpty(byte[] message) {
		try {
			return this.messages.readTree(message);
		}
		catch (JacksonException ex) {
			return this.messages.createObjectNode();
		}
	}

	/** The application's object as a record. */
	public Map<String, Object> toMap(Object data) {
		try {
			return this.records.convertValue(data, RECORD);
		}
		catch (IllegalArgumentException | JacksonException ex) {
			throw new IllegalArgumentException("The data cannot be written as a JSON object: " + data.getClass());
		}
	}

	/** A record as the application's type. */
	public Object fromMap(Map<String, Object> data, Type type) {
		return this.records.convertValue(data, this.records.constructType(type));
	}

	private static JsonMapper exact(JsonMapper mapper) {
		return mapper.rebuild().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
	}

}
