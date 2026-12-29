package com.stagepost.server.definition;

import java.util.regex.Pattern;

import com.stagepost.api.ErrorCode;
import com.stagepost.core.client.ClientService;
import com.stagepost.core.client.ClientServiceRepository;
import com.stagepost.server.error.RequestRefusedException;
import com.stagepost.server.outbox.TopicCreator;
import com.stagepost.server.security.AccessRules;
import com.stagepost.server.security.Caller;
import com.stagepost.server.sql.Texts;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Registers the calling services.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Service
public class ClientRegistrationService {

	/** The same rule as in the table, because the key becomes part of topic names. */
	private static final Pattern CLIENT_KEY = Pattern.compile("[a-z][a-z0-9-]{1,39}");

	private static final Pattern HOST = Pattern.compile("[A-Za-z0-9.-]{1,253}(:[0-9]{1,5})?");

	private final ClientServiceRepository clients;

	private final TopicCreator topics;

	private final AccessRules access;

	ClientRegistrationService(ClientServiceRepository clients, TopicCreator topics, AccessRules access) {
		this.clients = clients;
		this.topics = topics;
		this.access = access;
	}

	/**
	 * Saves the client and creates its two topics. If Kafka is down the client is registered anyway, and
	 * {@link TopicCreator} tries again later.
	 */
	public ClientService register(Caller caller, String clientKey, String oauthClientId, String ownerRole,
			String pageUrlHost) {
		access.requireAdmin(caller);
		check(clientKey != null && CLIENT_KEY.matcher(clientKey).matches(),
				"clientKey must be 2 to 40 lowercase letters, digits or '-', starting with a letter");
		check(isText(oauthClientId), "oauthClientId needs a value");
		check(isText(ownerRole), "ownerRole needs a value");
		check(pageUrlHost == null || HOST.matcher(pageUrlHost).matches(), "pageUrlHost must be a host name");
		ClientService client = clients
			.insert(new ClientService(null, clientKey, oauthClientId, ownerRole, pageUrlHost, caller.id(), null))
			.orElseThrow(() -> new RequestRefusedException(ErrorCode.INVALID_DATA,
					"clientKey or oauthClientId is already registered"));
		topics.create(client);
		return client;
	}

	private static boolean isText(String value) {
		return StringUtils.hasText(value) && value.length() <= 200 && Texts.canBeStored(value);
	}

	private static void check(boolean valid, String detail) {
		if (!valid) {
			throw new RequestRefusedException(ErrorCode.INVALID_DATA, detail);
		}
	}

}
