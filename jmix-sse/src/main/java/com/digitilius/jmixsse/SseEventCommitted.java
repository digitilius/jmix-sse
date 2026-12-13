// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

/**
 * Spring application event raised by the publisher; delivered to listeners after the publishing transaction
 * commits (see {@link SseDeliveryDispatcher}).
 */
public record SseEventCommitted(SseEvent event) {
}
