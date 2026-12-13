// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Open stream connections of this node; receives committed events and queues them to addressed connections.
 */
@Component("jsse_SseConnectionRegistry")
public class SseConnectionRegistry implements SseEventDelivery, SmartLifecycle {

    private final SseJournal journal;
    private final JmixSseProperties properties;
    private final Map<String, List<SseConnection>> byUser = new ConcurrentHashMap<>();
    private volatile boolean running;

    public SseConnectionRegistry(SseJournal journal, JmixSseProperties properties) {
        this.journal = journal;
        this.properties = properties;
    }

    /**
     * Opens a stream. If the user already has the maximum number of connections, the oldest one is closed.
     */
    public SseEmitter open(SseSubscriber subscriber, @Nullable Long lastEventId, SseHostSpi spi) {
        SseEmitter emitter = new SseEmitter(emitterTimeout(subscriber));
        SseConnection connection = new SseConnection(emitter, subscriber, lastEventId, spi, journal, properties,
                this::remove);
        List<SseConnection> evicted = new ArrayList<>();
        byUser.compute(subscriber.userId(), (user, list) -> {
            List<SseConnection> connections = list == null ? new CopyOnWriteArrayList<>() : list;
            connections.add(connection);
            while (connections.size() > properties.getMaxConnectionsPerUser()) {
                SseConnection oldest = connections.stream()
                        .min(Comparator.comparing(SseConnection::openedAt)).orElseThrow();
                connections.remove(oldest);
                evicted.add(oldest);
            }
            return connections;
        });
        evicted.forEach(c -> c.close("connection limit"));
        connection.start();
        return emitter;
    }

    @Override
    public void deliver(SseEvent event) {
        for (List<SseConnection> connections : byUser.values()) {
            for (SseConnection connection : connections) {
                if (connection.subscriber().isAddressee(event)) {
                    connection.offer(event);
                }
            }
        }
    }

    /** Number of open connections of the user on this node. */
    public int connectionCount(String userId) {
        List<SseConnection> connections = byUser.get(userId);
        return connections == null ? 0 : connections.size();
    }

    void remove(SseConnection connection) {
        byUser.computeIfPresent(connection.subscriber().userId(), (user, list) -> {
            list.remove(connection);
            return list.isEmpty() ? null : list;
        });
    }

    @Override
    public void start() {
        running = true;
    }

    /** Closes all streams before the web server shuts down; clients reconnect to another node. */
    @Override
    public void stop() {
        running = false;
        byUser.values().forEach(list -> list.forEach(c -> c.close("shutdown")));
        byUser.clear();
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    private long emitterTimeout(SseSubscriber subscriber) {
        if (subscriber.expiresAt() == null) {
            return 0; // no servlet async timeout; dead clients are detected by the heartbeat
        }
        // The connection closes itself at expiresAt; the servlet timeout is only a safety net.
        return Math.max(Duration.between(Instant.now(), subscriber.expiresAt()).toMillis(), 0) + 60_000;
    }
}
