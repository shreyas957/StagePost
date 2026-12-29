package com.stagepost.api.instance;

import java.util.List;
import java.util.UUID;

/**
 * Answer of {@code GET /api/v1/instances/{id}/history}: every visit, action and version of the data.
 *
 * <p>Created: 2026-12-29
 *
 * @param instanceId ID of the instance
 * @param visits visits with their actions, oldest first
 * @param revisions versions of the data, oldest first
 * @author Shreyas
 * @since 0.0.1
 */
public record InstanceHistory(UUID instanceId, List<HistoryVisit> visits, List<HistoryRevision> revisions) {
}
