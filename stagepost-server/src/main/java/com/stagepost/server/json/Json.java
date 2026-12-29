package com.stagepost.server.json;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;

import tools.jackson.core.StreamWriteFeature;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.stereotype.Component;

/**
 * Turns objects into JSON text and back. Decimal numbers become {@code BigDecimal}, so amounts stay
 * exact.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component
public class Json {

	private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
	};

	private final JsonMapper mapper;

	private final ObjectWriter sorted;

	private final ObjectWriter writtenOut;

	public Json(JsonMapper mapper) {
		this.mapper = mapper;
		this.sorted = mapper.writer(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
		this.writtenOut = mapper.writer().with(StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN);
	}

	/** Returns null for null. */
	public String write(Object value) {
		return (value != null) ? mapper.writeValueAsString(value) : null;
	}

	/** Returns null for null. */
	public Map<String, Object> read(String json) {
		return (json != null) ? mapper.readValue(json, MAP) : null;
	}

	public <T> T read(String json, Class<T> type) {
		return mapper.readValue(json, type);
	}

	/** With numbers written out in full, as PostgreSQL stores and returns them. */
	public int sizeInBytes(Object value) {
		return writtenOut.writeValueAsBytes(value).length;
	}

	/** SHA-256 of the JSON. Two maps with the same content in another order have the same hash. */
	public byte[] hash(Object value) {
		return sha256(sorted.writeValueAsBytes(value));
	}

	public static byte[] sha256(byte[] bytes) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(bytes);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("Every Java has SHA-256", ex);
		}
	}

	public static byte[] utf8(String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

}
