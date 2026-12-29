package com.stagepost.engine.definition;

/**
 * The types a field under {@code fields} can have, written in lower case in the workflow file.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public enum FieldType {

	STRING, NUMBER, BOOLEAN,

	/** Text such as {@code 2026-12-29}. */
	DATE

}
