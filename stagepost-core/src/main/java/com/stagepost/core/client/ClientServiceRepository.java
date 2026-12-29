package com.stagepost.core.client;

import java.util.List;
import java.util.Optional;

/**
 * Stores the calling services.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public interface ClientServiceRepository {

	/** Returns the saved row, or empty if the key or the OAuth client ID is already taken. */
	Optional<ClientService> insert(ClientService client);

	Optional<ClientService> find(long id);

	Optional<ClientService> findByClientKey(String clientKey);

	Optional<ClientService> findByOauthClientId(String oauthClientId);

	List<ClientService> findAll();

	/** Locks the row, so that two uploads for this client cannot take the same version number. */
	void lock(long id);

}
