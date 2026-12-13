// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Hands committed events to all {@link SseEventDelivery} beans. Failures are logged and never propagate
 * to the host, whose transaction is already committed.
 */
@Component("jsse_SseDeliveryDispatcher")
public class SseDeliveryDispatcher {

    private static final Logger log = LoggerFactory.getLogger(SseDeliveryDispatcher.class);

    private final ObjectProvider<SseEventDelivery> deliveries;

    public SseDeliveryDispatcher(ObjectProvider<SseEventDelivery> deliveries) {
        this.deliveries = deliveries;
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onCommitted(SseEventCommitted committed) {
        deliveries.orderedStream().forEach(delivery -> {
            try {
                delivery.deliver(committed.event());
            } catch (RuntimeException e) {
                log.warn("Delivery of SSE event {} failed", committed.event().id(), e);
            }
        });
    }
}
