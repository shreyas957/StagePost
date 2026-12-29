package com.stagepost.sdk.receive;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a method that is called when a record enters a state with {@code notify: true}. It takes one
 * {@link StateEvent}. It can run more than once for the same event, so it must be safe to repeat.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface OnState {

	/** Name of the workflow. */
	String value();

}
