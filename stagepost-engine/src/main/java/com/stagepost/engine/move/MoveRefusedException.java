package com.stagepost.engine.move;

import java.util.List;

/**
 * A start or an action that the workflow does not allow. Names fields but never shows their values.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class MoveRefusedException extends RuntimeException {

	private final RefusalReason reason;

	private final List<String> fields;

	public MoveRefusedException(RefusalReason reason, String message) {
		this(reason, message, List.of());
	}

	public MoveRefusedException(RefusalReason reason, String message, List<String> fields) {
		super(fields.isEmpty() ? message : message + ": " + String.join(", ", fields));
		this.reason = reason;
		this.fields = List.copyOf(fields);
	}

	public RefusalReason reason() {
		return reason;
	}

	/** The fields that caused an {@link RefusalReason#INVALID_DATA}; empty if it was something else. */
	public List<String> fields() {
		return fields;
	}

}
