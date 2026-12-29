package com.stagepost.server.security;

import com.stagepost.api.ErrorCode;
import com.stagepost.core.client.ClientService;
import com.stagepost.core.instance.WorkflowInstance;
import com.stagepost.engine.definition.StateDefinition;
import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.server.error.RequestRefusedException;

import org.springframework.stereotype.Component;

/**
 * Who may see and manage what. Who may act in a state is decided by the engine.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Component
public class AccessRules {

	private final String adminRole;

	AccessRules(SecuritySettings settings) {
		this.adminRole = settings.adminRole();
	}

	/** Whether the caller may see the record's data and history. */
	public boolean mayRead(Caller caller, WorkflowInstance instance, WorkflowDefinition definition,
			ClientService client) {
		if (caller.type() == CallerType.CLIENT) {
			return client.oauthClientId().equals(caller.oauthClientId());
		}
		return isStarter(caller, instance) || holdsRole(caller, definition);
	}

	public boolean isStarter(Caller caller, WorkflowInstance instance) {
		return caller.type() == CallerType.PERSON && instance.starterId().equals(caller.id());
	}

	/** Whether the person has a role that acts somewhere in this workflow. */
	public boolean holdsRole(Caller caller, WorkflowDefinition definition) {
		return definition.states()
			.values()
			.stream()
			.map(StateDefinition::role)
			.anyMatch(role -> role != null && !role.equals(WorkflowDefinition.STARTER) && caller.roles().contains(role));
	}

	/** Whether the person may retry or give up a failed delivery. */
	public boolean mayHandleFailure(Caller caller, WorkflowInstance instance, WorkflowDefinition definition) {
		return !isStarter(caller, instance) && holdsRole(caller, definition);
	}

	public boolean isAdmin(Caller caller) {
		return caller.roles().contains(adminRole);
	}

	public boolean isAdminRole(String role) {
		return adminRole.equals(role);
	}

	/** Whether the person may upload workflow files for this client. */
	public boolean isOwner(Caller caller, ClientService client) {
		return caller.roles().contains(client.ownerRole());
	}

	public void requireAdmin(Caller caller) {
		if (!isAdmin(caller)) {
			throw new RequestRefusedException(ErrorCode.NOT_PERMITTED, "Only an admin may do this");
		}
	}

	public void requirePerson(Caller caller) {
		if (caller.type() != CallerType.PERSON) {
			throw new RequestRefusedException(ErrorCode.NOT_PERMITTED, "Only a person may do this, with their own login");
		}
	}

}
