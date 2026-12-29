package com.stagepost.core.workflow;

/**
 * A warning about a draft, which an admin must accept with a reason.
 *
 * <p>Created: 2026-12-29
 *
 * @param line line in the file, starting at 1
 * @author Shreyas
 * @since 0.0.1
 */
public record VersionWarning(int line, String message) {
}
