package com.stagepost.server.web;

import com.stagepost.api.client.ClientAnswer;
import com.stagepost.api.client.RegisterClientRequest;
import com.stagepost.core.client.ClientService;
import com.stagepost.server.definition.ClientRegistrationService;
import com.stagepost.server.security.CurrentCaller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Registering calling services over REST.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@RestController
@RequestMapping("/api/v1/clients")
class ClientController {

	private final ClientRegistrationService registration;

	private final CurrentCaller caller;

	ClientController(ClientRegistrationService registration, CurrentCaller caller) {
		this.registration = registration;
		this.caller = caller;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	ClientAnswer register(@RequestBody RegisterClientRequest request) {
		ClientService client = registration.register(caller.get(), request.clientKey(), request.oauthClientId(),
				request.ownerRole(), request.pageUrlHost());
		return new ClientAnswer(client.clientKey(), client.oauthClientId(), client.ownerRole(), client.pageUrlHost());
	}

}
