// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import java.time.Instant;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The user behind a stream connection, as resolved by the host ({@link SseHostSpi}).
 *
 * @param userId    user id; events addressed to another user are not delivered
 * @param tenantId  tenant of the user, or {@code null}; events addressed to another tenant are not delivered
 * @param expiresAt expiry of the access token of this connection; the stream is closed at this moment
 *                  so the client reconnects with a fresh token and {@code Last-Event-ID}; {@code null} = no expiry
 * @param topics    subscribed topics, or {@code null} for all topics
 */
public record SseSubscriber(
        String userId,
        @Nullable String tenantId,
        @Nullable Instant expiresAt,
        @Nullable Set<String> topics) {

    /** Addressing check: tenant, user and topic of the event, where set, must match this subscriber. */
    public boolean isAddressee(SseEvent event) {
        return (event.tenantId() == null || event.tenantId().equals(tenantId))
                && (event.userId() == null || event.userId().equals(userId))
                && (event.topic() == null || topics == null || topics.contains(event.topic()));
    }
}
