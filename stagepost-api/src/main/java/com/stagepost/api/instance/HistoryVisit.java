package com.stagepost.api.instance;

import java.time.Instant;
import java.util.List;

/**
 * One entry of a record into a state.
 *
 * <p>Created: 2026-12-29
 *
 * @param visit number of the visit
 * @param state name of the state
 * @param enteredAt when the record entered it
 * @param leftAt when the record left it, or null
 * @param actions what people did in this visit, oldest first
 * @author Shreyas
 * @since 0.0.1
 */
public record HistoryVisit(int visit, String state, Instant enteredAt, Instant leftAt, List<HistoryAction> actions) {
}
