// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

/**
 * Receives events after commit for delivery to locally connected subscribers.
 * Implementations must not block: they are called on the thread that committed the host transaction.
 */
public interface SseEventDelivery {

    void deliver(SseEvent event);
}
