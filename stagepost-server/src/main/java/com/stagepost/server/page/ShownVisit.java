package com.stagepost.server.page;

import java.util.List;

/**
 * One stay in a state, with what people did there and what they changed.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
record ShownVisit(int visit, String state, String entered, List<Step> steps) {

	record Step(String person, String action, String comment, String time, List<ShownField> changes) {

		/** Leaves out the comment, which can contain customer data. */
		@Override
		public String toString() {
			return "Step[" + action + "]";
		}

	}

}
