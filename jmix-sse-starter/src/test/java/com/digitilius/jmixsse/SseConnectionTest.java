// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class SseConnectionTest {

    @Test
    void slowClientIsDisconnectedWhenQueueIsFull() {
        JmixSseProperties properties = new JmixSseProperties();
        properties.setMaxQueuedEvents(2);
        AtomicBoolean removed = new AtomicBoolean();
        SseConnection connection = new SseConnection(new SseEmitter(), new SseSubscriber("alice", null, null, null),
                null, new SseHostSpi() {
                    @Override
                    public SseSubscriber resolveSubscriber(jakarta.servlet.http.HttpServletRequest request) {
                        return null;
                    }
                }, mock(SseJournal.class), properties, c -> removed.set(true));
        // The writer thread is not started, as if it were blocked on a client that does not read.

        assertThat(connection.offer(event(1))).isTrue();
        assertThat(connection.offer(event(2))).isTrue();
        assertThat(connection.offer(event(3))).isFalse();

        assertThat(connection.isClosed()).isTrue();
        assertThat(removed).isTrue();
        assertThat(connection.offer(event(4))).isFalse();
    }

    @Test
    void addressingMatchesTenantUserAndTopic() {
        SseSubscriber alice = new SseSubscriber("alice", "alpha", null, java.util.Set.of("articles"));
        assertThat(alice.isAddressee(new SseEvent(1L, Instant.now(), "t", "alpha", null, null, "{}"))).isTrue();
        assertThat(alice.isAddressee(new SseEvent(1L, Instant.now(), "t", "beta", null, null, "{}"))).isFalse();
        assertThat(alice.isAddressee(new SseEvent(1L, Instant.now(), "t", null, "bob", null, "{}"))).isFalse();
        assertThat(alice.isAddressee(new SseEvent(1L, Instant.now(), "t", "alpha", "alice", "articles", "{}")))
                .isTrue();
        assertThat(alice.isAddressee(new SseEvent(1L, Instant.now(), "t", "alpha", null, "tasks", "{}"))).isFalse();
    }

    private static SseEvent event(long id) {
        return new SseEvent(id, Instant.now(), "t", null, null, null, "{}");
    }
}
