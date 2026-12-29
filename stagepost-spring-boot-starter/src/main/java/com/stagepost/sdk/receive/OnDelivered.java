package com.stagepost.sdk.receive;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks the method that saves a finished record. It takes one {@link DeliveredRecord} and runs in a
 * database transaction together with the SDK's own bookkeeping, so a record is saved once. Each workflow
 * has exactly one such method.
 *
 * <p>Throw {@link RecordChangedException} if the record has changed in the meantime. Any other exception
 * means a failed save, which is tried again.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface OnDelivered {

	/** Name of the workflow. */
	String value();

}
