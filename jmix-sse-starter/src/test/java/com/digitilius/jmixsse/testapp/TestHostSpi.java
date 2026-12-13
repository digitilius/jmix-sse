// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse.testapp;

import com.digitilius.jmixsse.SseEvent;
import com.digitilius.jmixsse.SseHostSpi;
import com.digitilius.jmixsse.SseSubscriber;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.test.context.TestComponent;

/**
 * Test host SPI. Token format: {@code Bearer <user>:<tenant>[:<expiresInMillis>]}.
 * An event whose payload contains {@code "deniedFor":"<user>"} is not visible to that user.
 */
@TestComponent
public class TestHostSpi implements SseHostSpi {

    @Override
    public @Nullable SseSubscriber resolveSubscriber(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return null;
        }
        String[] parts = header.substring("Bearer ".length()).split(":");
        Instant expiresAt = parts.length > 2 ? Instant.now().plusMillis(Long.parseLong(parts[2])) : null;
        return new SseSubscriber(parts[0], parts[1], expiresAt, null);
    }

    @Override
    public boolean isVisible(SseEvent event, SseSubscriber subscriber) {
        return !event.payload().contains("\"deniedFor\":\"" + subscriber.userId() + "\"");
    }
}
