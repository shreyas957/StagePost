package com.stagepost.engine.move;

import com.stagepost.engine.definition.ActionDefinition;

/**
 * An action a person can take now.
 *
 * <p>Created: 2026-12-29
 *
 * @param peopleSoFar how many people have chosen it in this visit
 * @author Shreyas
 * @since 0.0.1
 */
public record OfferedAction(ActionDefinition action, int peopleSoFar) {
}
