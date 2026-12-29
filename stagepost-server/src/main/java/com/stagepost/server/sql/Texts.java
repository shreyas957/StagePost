package com.stagepost.server.sql;

/**
 * Which text PostgreSQL can store.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public final class Texts {

	private Texts() {
	}

	/** PostgreSQL refuses the character 0 and halves of surrogate pairs. */
	public static boolean canBeStored(String text) {
		return text.codePoints().noneMatch(c -> c == 0 || c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE);
	}

}
