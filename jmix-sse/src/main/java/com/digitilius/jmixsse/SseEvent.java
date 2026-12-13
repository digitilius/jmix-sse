// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * An event as stored in the journal and delivered to streams.
 *
 * @param id        journal id, used as the SSE {@code id:} and {@code Last-Event-ID}; {@code null} for transient events
 * @param createdAt time of publication
 * @param type      SSE event name, defined by the host
 * @param tenantId  tenant the event is addressed to, or {@code null}
 * @param userId    user the event is addressed to, or {@code null}
 * @param topic     topic the event is addressed to, or {@code null}
 * @param payload   JSON payload owned by the host
 */
public record SseEvent(
        @Nullable Long id,
        Instant createdAt,
        String type,
        @Nullable String tenantId,
        @Nullable String userId,
        @Nullable String topic,
        String payload) {

    /** Whether the event is transient: delivered to open streams only, never stored or replayed. */
    public boolean isTransient() {
        return id == null;
    }
}
