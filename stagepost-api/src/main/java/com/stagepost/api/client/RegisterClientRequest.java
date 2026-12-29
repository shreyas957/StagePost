package com.stagepost.api.client;

/**
 * Body of {@code POST /api/v1/clients}.
 *
 * <p>Created: 2026-12-29
 *
 * @param clientKey short name of the calling service; part of its topic names
 * @param oauthClientId the client ID it signs in with
 * @param ownerRole role that may upload workflow drafts for it
 * @param pageUrlHost the only host allowed in a {@code pageUrl}, or null if it may not send any
 * @author Shreyas
 * @since 0.0.1
 */
public record RegisterClientRequest(String clientKey, String oauthClientId, String ownerRole, String pageUrlHost) {
}
