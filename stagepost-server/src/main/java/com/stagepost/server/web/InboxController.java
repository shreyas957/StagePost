package com.stagepost.server.web;

import java.util.List;

import com.stagepost.api.instance.InstanceSummary;
import com.stagepost.server.instance.InstanceQueryService;
import com.stagepost.server.security.CurrentCaller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The records waiting for a person, over REST.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@RestController
class InboxController {

	private final InstanceQueryService queries;

	private final CurrentCaller caller;

	InboxController(InstanceQueryService queries, CurrentCaller caller) {
		this.queries = queries;
		this.caller = caller;
	}

	@GetMapping("/api/v1/inbox")
	List<InstanceSummary> inbox() {
		return queries.inbox(caller.get()).stream().map(Answers::summary).toList();
	}

}
