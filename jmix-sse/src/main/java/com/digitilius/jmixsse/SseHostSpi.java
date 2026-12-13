// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;

/**
 * Host SPI of the stream endpoint. The host provides exactly one bean of this type.
 * <p>
 * Authentication itself (the {@code Authorization} header) is done by the host security filter chain;
 * the endpoint path must be protected there.
 */
public interface SseHostSpi {

    /**
     * Resolves the subscriber of the current request: user, tenant, token expiry and optional topics.
     *
     * @return the subscriber, or {@code null} if the request is not authenticated (the endpoint answers 401)
     */
    @Nullable
    SseSubscriber resolveSubscriber(HttpServletRequest request);

    /**
     * Whether the event may be sent to the subscriber. Called for every addressed event, live and replayed,
     * on a stream thread without the request security context, so decide by {@link SseSubscriber#userId()}.
     */
    default boolean isVisible(SseEvent event, SseSubscriber subscriber) {
        return true;
    }
}
