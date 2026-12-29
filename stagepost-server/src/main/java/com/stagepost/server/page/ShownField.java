package com.stagepost.server.page;

import java.util.List;

/**
 * One field of a record, as text.
 *
 * <p>Created: 2026-12-29
 *
 * @param masked covered until the person opens it
 * @param input the kind of input, or null if the person cannot change it now
 * @param entered what the input holds: the current value, or what the person typed before a refusal
 * @param neededFor the actions that need a value here
 * @author Shreyas
 * @since 0.0.1
 */
record ShownField(String name, boolean masked, String before, String now, boolean changed, String input,
		String entered, List<String> neededFor) {

	/** Leaves out the values, so that they cannot end up in a log. */
	@Override
	public String toString() {
		return "ShownField[" + name + "]";
	}

}
