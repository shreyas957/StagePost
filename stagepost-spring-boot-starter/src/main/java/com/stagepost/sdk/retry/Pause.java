package com.stagepost.sdk.retry;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Waits between two tries. Ends early when the application stops.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class Pause {

	private volatile CountDownLatch stopped = new CountDownLatch(1);

	/** @throws StoppingException if the application is stopping */
	public void await(Duration time) {
		try {
			if (this.stopped.await(time.toMillis(), TimeUnit.MILLISECONDS)) {
				throw new StoppingException();
			}
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new StoppingException();
		}
	}

	public void start() {
		this.stopped = new CountDownLatch(1);
	}

	public void stop() {
		this.stopped.countDown();
	}

}
