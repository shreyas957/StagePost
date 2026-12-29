package com.stagepost.server.instance;

import java.util.List;

import com.stagepost.core.instance.InstanceRevision;

/**
 * An instance with every version of its data, oldest first.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record InstanceWithRevisions(OpenedInstance opened, List<InstanceRevision> revisions) {
}
