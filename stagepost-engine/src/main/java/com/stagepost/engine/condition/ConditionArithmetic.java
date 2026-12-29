package com.stagepost.engine.condition;

import java.lang.reflect.Array;
import java.math.MathContext;
import java.util.Collection;
import java.util.stream.IntStream;

import org.apache.commons.jexl3.JexlArithmetic;

/**
 * JEXL's operators, cut down to what conditions need: comparing, calculating, {@code =~} on lists, and
 * true or false values that really are booleans. This blocks regular expressions, which can run for ever.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class ConditionArithmetic extends JexlArithmetic {

	ConditionArithmetic(boolean strict) {
		super(strict);
	}

	private ConditionArithmetic(boolean strict, MathContext context, int scale) {
		super(strict, context, scale);
	}

	@Override
	protected JexlArithmetic createWithOptions(boolean strict, MathContext context, int scale) {
		return new ConditionArithmetic(strict, context, scale);
	}

	/** {@code value =~ list}. Compares like {@code ==}, so 5 is found in a list of any number type. */
	@Override
	public Boolean contains(Object container, Object value) {
		if (container instanceof Collection<?> list) {
			return list.stream().anyMatch(item -> equals(value, item));
		}
		if (container != null && container.getClass().isArray()) {
			return IntStream.range(0, Array.getLength(container))
				.anyMatch(i -> equals(value, Array.get(container, i)));
		}
		throw new ArithmeticException("=~ needs a list");
	}

	/** By default JEXL turns text and numbers into true or false. */
	@Override
	public boolean toBoolean(Object value) {
		if (value instanceof Boolean bool) {
			return bool;
		}
		throw new ArithmeticException("not true or false");
	}

	@Override
	public Boolean startsWith(Object left, Object right) {
		throw notAllowed();
	}

	@Override
	public Boolean endsWith(Object left, Object right) {
		throw notAllowed();
	}

	@Override
	public Iterable<?> createRange(Object from, Object to) {
		throw notAllowed();
	}

	@Override
	public Object and(Object left, Object right) {
		throw notAllowed();
	}

	@Override
	public Object or(Object left, Object right) {
		throw notAllowed();
	}

	@Override
	public Object xor(Object left, Object right) {
		throw notAllowed();
	}

	@Override
	public Object complement(Object value) {
		throw notAllowed();
	}

	@Override
	public Object shiftLeft(Object left, Object right) {
		throw notAllowed();
	}

	@Override
	public Object shiftRight(Object left, Object right) {
		throw notAllowed();
	}

	@Override
	public Object shiftRightUnsigned(Object left, Object right) {
		throw notAllowed();
	}

	private static ArithmeticException notAllowed() {
		return new ArithmeticException("operator not allowed");
	}

}
