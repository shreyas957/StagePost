package com.stagepost.sdk.handler;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.util.function.Supplier;

import org.springframework.util.ReflectionUtils;

/**
 * One annotated method of the team.
 *
 * <p>Created: 2026-12-29
 *
 * @param bean gives the object the method belongs to
 * @param method the method, which takes one argument
 * @param dataType the team's class for the record, or null if the method receives none
 * @author Shreyas
 * @since 0.0.1
 */
public record TeamMethod(Supplier<Object> bean, Method method, Type dataType) {

	/** Calls the method and throws whatever it throws. */
	public void call(Object argument) throws Throwable {
		ReflectionUtils.makeAccessible(this.method);
		try {
			this.method.invoke(this.bean.get(), argument);
		}
		catch (InvocationTargetException ex) {
			throw ex.getTargetException();
		}
	}

	@Override
	public String toString() {
		return this.method.getDeclaringClass().getSimpleName() + "." + this.method.getName();
	}

}
