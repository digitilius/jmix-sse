// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What the host publishes. Build it with {@link #builder(String)} and pass it to {@link SseEventPublisher#publish},
 * or publish it as a Spring application event inside the host transaction.
 * <p>
 * Addressing fields that are {@code null} do not restrict delivery; the host visibility check still applies.
 */
public final class SseEventRequest {

    private final String type;
    private final @Nullable String tenantId;
    private final @Nullable String userId;
    private final @Nullable String topic;
    private final @Nullable Object payload;
    private final @Nullable String idempotencyKey;
    private final boolean transientEvent;

    private SseEventRequest(Builder b) {
        this.type = b.type;
        this.tenantId = b.tenantId;
        this.userId = b.userId;
        this.topic = b.topic;
        this.payload = b.payload;
        this.idempotencyKey = b.idempotencyKey;
        this.transientEvent = b.transientEvent;
    }

    public static Builder builder(String type) {
        return new Builder(type);
    }

    public String getType() {
        return type;
    }

    public @Nullable String getTenantId() {
        return tenantId;
    }

    public @Nullable String getUserId() {
        return userId;
    }

    public @Nullable String getTopic() {
        return topic;
    }

    /** Payload: a {@link JsonPayload} with ready JSON text, or any object serialized with Jackson. */
    public @Nullable Object getPayload() {
        return payload;
    }

    public @Nullable String getIdempotencyKey() {
        return idempotencyKey;
    }

    public boolean isTransient() {
        return transientEvent;
    }

    /** Ready JSON text to be stored and sent as is. */
    public record JsonPayload(String json) {
    }

    public static final class Builder {

        private final String type;
        private @Nullable String tenantId;
        private @Nullable String userId;
        private @Nullable String topic;
        private @Nullable Object payload;
        private @Nullable String idempotencyKey;
        private boolean transientEvent;

        private Builder(String type) {
            this.type = Objects.requireNonNull(type, "type");
        }

        public Builder tenant(@Nullable String tenantId) {
            this.tenantId = tenantId;
            return this;
        }

        public Builder user(@Nullable String userId) {
            this.userId = userId;
            return this;
        }

        public Builder topic(@Nullable String topic) {
            this.topic = topic;
            return this;
        }

        /** Payload object, serialized to JSON with Jackson. */
        public Builder payload(@Nullable Object payload) {
            this.payload = payload;
            return this;
        }

        /** Payload as ready JSON text. */
        public Builder payloadJson(String json) {
            this.payload = new JsonPayload(Objects.requireNonNull(json, "json"));
            return this;
        }

        /** A repeated publication with the same key returns the stored event instead of adding a duplicate. */
        public Builder idempotencyKey(@Nullable String idempotencyKey) {
            this.idempotencyKey = idempotencyKey;
            return this;
        }

        /** Transient events go to open streams only and are not written to the journal. */
        public Builder transientEvent(boolean transientEvent) {
            this.transientEvent = transientEvent;
            return this;
        }

        public SseEventRequest build() {
            if (transientEvent && idempotencyKey != null) {
                throw new IllegalArgumentException("Transient events do not support idempotency keys");
            }
            return new SseEventRequest(this);
        }
    }
}
