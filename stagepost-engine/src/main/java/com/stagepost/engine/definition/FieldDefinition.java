package com.stagepost.engine.definition;

/**
 * A field listed under {@code fields} in a workflow file.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record FieldDefinition(String name, FieldType type, boolean required, boolean masked, int line) {
}
