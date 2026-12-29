package com.stagepost.engine.move;

import com.stagepost.core.ActorType;

/**
 * Who started an instance.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record Starter(String id, ActorType type) {
}
