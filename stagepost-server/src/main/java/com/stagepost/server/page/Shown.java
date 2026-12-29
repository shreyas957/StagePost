package com.stagepost.server.page;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Times and line breaks as text for a page.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
final class Shown {

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'")
		.withZone(ZoneOffset.UTC);

	private Shown() {
	}

	/** Browsers send every line break as \r\n, whatever it was before. */
	static String lines(String text) {
		return (text != null) ? text.replace("\r\n", "\n").replace('\r', '\n') : null;
	}

	static String time(Instant time) {
		return (time != null) ? TIME.format(time) : "";
	}

	/** How long ago, in its largest unit. */
	static String since(Instant time) {
		Duration passed = Duration.between(time, Instant.now());
		if (passed.toDays() > 0) {
			return count(passed.toDays(), "day");
		}
		if (passed.toHours() > 0) {
			return count(passed.toHours(), "hour");
		}
		return count(Math.max(passed.toMinutes(), 0), "minute");
	}

	private static String count(long number, String unit) {
		return number + " " + unit + ((number == 1) ? "" : "s");
	}

}
