package com.stagepost.server.instance;

import com.stagepost.core.instance.InstanceRow;

/**
 * An instance in a list, with the name of its workflow. Never holds record data.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record ListedInstance(InstanceRow row, String workflow) {
}
