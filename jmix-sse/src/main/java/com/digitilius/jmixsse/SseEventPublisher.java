// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

/**
 * Publishing API for the host.
 * <p>
 * The call joins the current host transaction (or starts its own): the journal record is written in that
 * transaction, and delivery to streams happens only after it commits. A rollback stores and delivers nothing.
 */
public interface SseEventPublisher {

    /**
     * Publishes an event.
     *
     * @return the stored event (with id), the previously stored event for a repeated idempotency key,
     *     or the transient event (without id)
     */
    SseEvent publish(SseEventRequest request);
}
