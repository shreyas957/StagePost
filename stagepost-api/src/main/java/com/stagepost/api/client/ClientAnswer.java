package com.stagepost.api.client;

/**
 * A registered calling service.
 *
 * <p>Created: 2026-12-29
 *
 * @param clientKey short name of the calling service
 * @param oauthClientId the client ID it signs in with
 * @param ownerRole role that may upload workflow drafts for it
 * @param pageUrlHost the only host allowed in a {@code pageUrl}, or null
 * @author Shreyas
 * @since 0.0.1
 */
public record ClientAnswer(String clientKey, String oauthClientId, String ownerRole, String pageUrlHost) {
}
