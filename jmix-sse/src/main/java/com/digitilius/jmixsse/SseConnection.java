// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * One open stream. Events are queued by the delivery thread and written by the connection's own virtual thread,
 * so a slow client never blocks the host. A full queue means a slow client: the connection is closed and the
 * client catches up with {@code Last-Event-ID} on reconnect.
 */
class SseConnection {

    private static final Logger log = LoggerFactory.getLogger(SseConnection.class);
    private static final Object CLOSE = new Object();
    private static final int REPLAY_PAGE = 500;

    private final SseEmitter emitter;
    private final SseSubscriber subscriber;
    private final @Nullable Long lastEventId;
    private final SseHostSpi spi;
    private final SseJournal journal;
    private final JmixSseProperties properties;
    private final Consumer<SseConnection> onClose;
    private final BlockingQueue<Object> queue;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final Clock clock = Clock.systemUTC();
    private final Instant openedAt;

    SseConnection(SseEmitter emitter, SseSubscriber subscriber, @Nullable Long lastEventId, SseHostSpi spi,
                  SseJournal journal, JmixSseProperties properties, Consumer<SseConnection> onClose) {
        this.emitter = emitter;
        this.subscriber = subscriber;
        this.lastEventId = lastEventId;
        this.spi = spi;
        this.journal = journal;
        this.properties = properties;
        this.onClose = onClose;
        this.queue = new LinkedBlockingQueue<>(properties.getMaxQueuedEvents());
        this.openedAt = clock.instant();
        emitter.onCompletion(() -> close("completed"));
        emitter.onTimeout(() -> close("timeout"));
        emitter.onError(e -> close("error"));
    }

    SseSubscriber subscriber() {
        return subscriber;
    }

    Instant openedAt() {
        return openedAt;
    }

    boolean isClosed() {
        return closed.get();
    }

    void start() {
        Thread.ofVirtual().name("jmix-sse-" + subscriber.userId()).start(this::run);
    }

    /** Queues an addressed event; never blocks. Returns {@code false} if the client was too slow and is dropped. */
    boolean offer(SseEvent event) {
        if (closed.get()) {
            return false;
        }
        if (!queue.offer(event)) {
            log.debug("Closing slow SSE client of user {}", subscriber.userId());
            close("slow client");
            return false;
        }
        return true;
    }

    void close(String reason) {
        if (closed.compareAndSet(false, true)) {
            log.debug("SSE connection of user {} closed: {}", subscriber.userId(), reason);
            onClose.accept(this);
            queue.clear();
            queue.offer(CLOSE);
            // Complete on a separate thread: the writer may hold the emitter while blocked on a slow client.
            Thread.ofVirtual().start(emitter::complete);
        }
    }

    private void run() {
        try {
            emitter.send(SseEmitter.event().comment("connected"));
            long replayedUpTo = replay();
            long heartbeat = properties.getHeartbeatInterval().toMillis();
            long nextHeartbeat = clock.millis() + heartbeat;
            Long expiresAt = subscriber.expiresAt() == null ? null : subscriber.expiresAt().toEpochMilli();
            while (!closed.get()) {
                long now = clock.millis();
                if (expiresAt != null && now >= expiresAt) {
                    close("token expired");
                    return;
                }
                if (now >= nextHeartbeat) {
                    emitter.send(SseEmitter.event().comment("ping"));
                    nextHeartbeat = now + heartbeat;
                }
                long wait = nextHeartbeat - now;
                if (expiresAt != null) {
                    wait = Math.min(wait, expiresAt - now);
                }
                Object item = queue.poll(Math.max(wait, 1), TimeUnit.MILLISECONDS);
                if (item instanceof SseEvent event && (event.id() == null || event.id() > replayedUpTo)) {
                    sendIfVisible(event);
                }
            }
        } catch (IOException | IllegalStateException e) {
            close("send failed");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            close("interrupted");
        } catch (RuntimeException e) {
            log.warn("SSE connection of user {} failed", subscriber.userId(), e);
            close("failure");
        }
    }

    /**
     * Sends stored events after {@code Last-Event-ID} if that id is still in the journal and inside the replay
     * window; an unknown or too old id is not an error, the stream just starts with live events.
     *
     * @return the highest journal id read, so live events already replayed are skipped
     */
    private long replay() throws IOException {
        if (lastEventId == null) {
            return 0;
        }
        Instant windowStart = clock.instant().minus(properties.getReplayWindow());
        boolean inWindow = journal.findById(lastEventId)
                .map(e -> !e.createdAt().isBefore(windowStart))
                .orElse(false);
        if (!inWindow) {
            return 0;
        }
        long cursor = lastEventId;
        int sent = 0;
        while (!closed.get()) {
            var page = journal.findAfter(cursor, REPLAY_PAGE);
            for (SseEvent event : page) {
                cursor = event.id();
                if (sent < properties.getMaxReplayEvents() && sendIfVisible(event)) {
                    sent++;
                }
            }
            if (page.size() < REPLAY_PAGE) {
                break;
            }
        }
        return cursor;
    }

    private boolean sendIfVisible(SseEvent event) throws IOException {
        if (!subscriber.isAddressee(event)) {
            return false;
        }
        boolean visible;
        try {
            visible = spi.isVisible(event, subscriber);
        } catch (RuntimeException e) {
            log.warn("SSE visibility check failed for event {} and user {}", event.id(), subscriber.userId(), e);
            visible = false;
        }
        if (!visible) {
            return false;
        }
        SseEmitter.SseEventBuilder frame = SseEmitter.event().name(event.type()).data(event.payload());
        if (event.id() != null) {
            frame.id(String.valueOf(event.id()));
        }
        emitter.send(frame);
        return true;
    }
}
