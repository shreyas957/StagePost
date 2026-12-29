package com.stagepost.sdk.retry;

import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs something again after it failed, with a longer wait each time.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class Retries {

	private static final Logger log = LoggerFactory.getLogger(Retries.class);

	private final int retries;

	private final List<Duration> waits;

	private final Pause pause;

	/**
	 * @param retries how many times to try again after the first try
	 * @param waits waits before each retry; the last one repeats
	 */
	public Retries(int retries, List<Duration> waits, Pause pause) {
		this.retries = retries;
		this.waits = waits;
		this.pause = pause;
	}

	/**
	 * @param what names the work in the log
	 * @return what the first successful try returned
	 * @throws Throwable what the last try threw, or an exception that {@code giveUpOn} names
	 */
	public <T> T run(String what, Class<? extends Throwable> giveUpOn, Try<T> work) throws Throwable {
		for (int retry = 0;; retry++) {
			try {
				return work.run();
			}
			catch (Throwable ex) {
				if (giveUpOn.isInstance(ex)) {
					throw ex;
				}
				log.warn("{} failed, try {} of {}", what, retry + 1, this.retries + 1, SafeCopy.of(ex));
				if (retry == this.retries) {
					throw ex;
				}
				this.pause.await(this.waits.get(Math.min(retry, this.waits.size() - 1)));
			}
		}
	}

	/** One try. */
	@FunctionalInterface
	public interface Try<T> {

		T run() throws Throwable;

	}

}
