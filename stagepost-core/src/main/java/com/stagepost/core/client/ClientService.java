package com.stagepost.core.client;

import java.time.Instant;

/**
 * A registered calling service: one team's application.
 *
 * <p>Created: 2026-12-29
 *
 * @param id null until it is saved
 * @param clientKey short name; part of the Kafka topic names
 * @param oauthClientId the client ID it signs in with
 * @param ownerRole role that may upload workflow drafts for it
 * @param pageUrlHost the only host allowed in a page link, or null if it may not send links
 * @author Shreyas
 * @since 0.0.1
 */
public record ClientService(Long id, String clientKey, String oauthClientId, String ownerRole, String pageUrlHost,
		String createdBy, Instant createdAt) {
}
