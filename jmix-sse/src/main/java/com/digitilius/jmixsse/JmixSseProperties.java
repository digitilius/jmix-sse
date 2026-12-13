// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the jmix-sse addon, prefix {@code jmix.sse}.
 */
@ConfigurationProperties(prefix = "jmix.sse")
public class JmixSseProperties {

    /** How long journal records are kept before the cleaner deletes them. */
    private Duration retention = Duration.ofHours(24);

    /** How often the cleaner deletes expired journal records. */
    private Duration cleanupInterval = Duration.ofMinutes(10);

    /** Path of the stream endpoint. */
    private String path = "/events";

    /** How far back {@code Last-Event-ID} replay reaches; older ids start the stream with live events. */
    private Duration replayWindow = Duration.ofMinutes(5);

    /** Maximum number of events replayed on one reconnect. */
    private int maxReplayEvents = 1000;

    /** Interval of heartbeat comments in the stream. */
    private Duration heartbeatInterval = Duration.ofSeconds(25);

    /** Open streams per user on one node; a new stream over the limit closes the oldest one. */
    private int maxConnectionsPerUser = 5;

    /** Events queued per stream; a client that falls this far behind is disconnected. */
    private int maxQueuedEvents = 256;

    public Duration getRetention() {
        return retention;
    }

    public void setRetention(Duration retention) {
        this.retention = retention;
    }

    public Duration getCleanupInterval() {
        return cleanupInterval;
    }

    public void setCleanupInterval(Duration cleanupInterval) {
        this.cleanupInterval = cleanupInterval;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public Duration getReplayWindow() {
        return replayWindow;
    }

    public void setReplayWindow(Duration replayWindow) {
        this.replayWindow = replayWindow;
    }

    public int getMaxReplayEvents() {
        return maxReplayEvents;
    }

    public void setMaxReplayEvents(int maxReplayEvents) {
        this.maxReplayEvents = maxReplayEvents;
    }

    public Duration getHeartbeatInterval() {
        return heartbeatInterval;
    }

    public void setHeartbeatInterval(Duration heartbeatInterval) {
        this.heartbeatInterval = heartbeatInterval;
    }

    public int getMaxConnectionsPerUser() {
        return maxConnectionsPerUser;
    }

    public void setMaxConnectionsPerUser(int maxConnectionsPerUser) {
        this.maxConnectionsPerUser = maxConnectionsPerUser;
    }

    public int getMaxQueuedEvents() {
        return maxQueuedEvents;
    }

    public void setMaxQueuedEvents(int maxQueuedEvents) {
        this.maxQueuedEvents = maxQueuedEvents;
    }
}
