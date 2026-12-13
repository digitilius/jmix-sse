// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import java.time.Clock;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * Deletes journal records older than {@code jmix.sse.retention} every {@code jmix.sse.cleanup-interval}.
 * Uses its own single daemon thread, so the host does not need {@code @EnableScheduling}.
 * Safe to run on several nodes at once.
 */
@Component("jsse_SseJournalCleaner")
public class SseJournalCleaner implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(SseJournalCleaner.class);

    private final SseJournal journal;
    private final JmixSseProperties properties;
    private final Clock clock = Clock.systemUTC();
    private @Nullable ScheduledExecutorService executor;

    public SseJournalCleaner(SseJournal journal, JmixSseProperties properties) {
        this.journal = journal;
        this.properties = properties;
    }

    /** Deletes expired records now; returns the number of deleted records. */
    public int purgeExpired() {
        int deleted = journal.deleteCreatedBefore(clock.instant().minus(properties.getRetention()));
        if (deleted > 0) {
            log.debug("Deleted {} expired SSE journal records", deleted);
        }
        return deleted;
    }

    @Override
    public synchronized void start() {
        long interval = properties.getCleanupInterval().toMillis();
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "jmix-sse-cleaner");
            t.setDaemon(true);
            return t;
        });
        executor.scheduleWithFixedDelay(this::purgeSafely, interval, interval, TimeUnit.MILLISECONDS);
    }

    @Override
    public synchronized void stop() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    @Override
    public synchronized boolean isRunning() {
        return executor != null;
    }

    private void purgeSafely() {
        try {
            purgeExpired();
        } catch (RuntimeException e) {
            log.warn("SSE journal cleanup failed", e);
        }
    }
}
