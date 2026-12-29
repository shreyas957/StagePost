package com.stagepost.server.web;

import java.util.UUID;

import com.stagepost.api.instance.ActionRequest;
import com.stagepost.api.instance.InstanceAnswer;
import com.stagepost.api.instance.InstanceDetails;
import com.stagepost.api.instance.InstanceHistory;
import com.stagepost.api.instance.StartRequest;
import com.stagepost.server.delivery.DeliveryService;
import com.stagepost.server.instance.InstanceQueryService;
import com.stagepost.server.instance.MoveService;
import com.stagepost.server.instance.StartResult;
import com.stagepost.server.instance.StartService;
import com.stagepost.server.security.CurrentCaller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Everything about one instance over REST.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@RestController
@RequestMapping("/api/v1/instances")
class InstanceController {

	private final StartService starts;

	private final MoveService moves;

	private final DeliveryService deliveries;

	private final InstanceQueryService queries;

	private final CurrentCaller caller;

	InstanceController(StartService starts, MoveService moves, DeliveryService deliveries,
			InstanceQueryService queries, CurrentCaller caller) {
		this.starts = starts;
		this.moves = moves;
		this.deliveries = deliveries;
		this.queries = queries;
		this.caller = caller;
	}

	/** Answers 201 for a new instance, and 200 if the same request was sent before. */
	@PostMapping
	ResponseEntity<InstanceAnswer> start(
			@RequestHeader(StartRequest.IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
			@RequestBody StartRequest request) {
		StartResult result = starts.start(caller.get(), idempotencyKey, request);
		return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.answer());
	}

	@GetMapping("/{id}")
	InstanceDetails get(@PathVariable UUID id) {
		return Answers.details(queries.get(caller.get(), id));
	}

	@GetMapping("/{id}/history")
	InstanceHistory history(@PathVariable UUID id) {
		return Answers.history(queries.history(caller.get(), id));
	}

	@PostMapping("/{id}/actions")
	InstanceAnswer act(@PathVariable UUID id, @RequestBody ActionRequest request) {
		return moves.act(caller.get(), id, request);
	}

	@PostMapping("/{id}/cancel")
	InstanceAnswer cancel(@PathVariable UUID id) {
		return moves.cancel(caller.get(), id);
	}

	@PostMapping("/{id}/retry")
	InstanceAnswer retry(@PathVariable UUID id) {
		return deliveries.retry(caller.get(), id);
	}

	@PostMapping("/{id}/close")
	InstanceAnswer close(@PathVariable UUID id) {
		return deliveries.close(caller.get(), id);
	}

}
