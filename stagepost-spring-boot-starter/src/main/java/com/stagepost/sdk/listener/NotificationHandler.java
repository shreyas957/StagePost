package com.stagepost.sdk.listener;

import java.util.List;

import com.stagepost.api.event.StateEnteredEvent;
import com.stagepost.sdk.handler.HandlerRegistry;
import com.stagepost.sdk.handler.TeamMethod;
import com.stagepost.sdk.receive.EndedEvent;
import com.stagepost.sdk.receive.StateEvent;
import com.stagepost.sdk.retry.Retries;
import com.stagepost.sdk.retry.StoppingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tells the team's {@code @OnState} and {@code @OnEnded} methods. Nothing waits for them, so one that keeps
 * failing is logged and left behind.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class NotificationHandler {

	private static final Logger log = LoggerFactory.getLogger(NotificationHandler.class);

	private final HandlerRegistry methods;

	private final Retries retries;

	public NotificationHandler(HandlerRegistry methods, Retries retries) {
		this.methods = methods;
		this.retries = retries;
	}

	public void handle(StateEnteredEvent event) {
		tell(this.methods.state(event.workflow()), new StateEvent(event.instanceId(), event.workflow(), event.state(),
				event.visit(), event.recordKey()));
	}

	public void handle(com.stagepost.api.event.EndedEvent event) {
		tell(this.methods.ended(event.workflow()), new EndedEvent(event.instanceId(), event.workflow(),
				event.status(), event.endState(), event.recordKey()));
	}

	private void tell(List<TeamMethod> methods, Object event) {
		for (TeamMethod method : methods) {
			try {
				this.retries.run("Calling " + method, StoppingException.class, () -> {
					method.call(event);
					return null;
				});
			}
			catch (StoppingException ex) {
				throw ex;
			}
			catch (Throwable ex) {
				log.error("Giving up on {} for this event", method);
			}
		}
	}

}
