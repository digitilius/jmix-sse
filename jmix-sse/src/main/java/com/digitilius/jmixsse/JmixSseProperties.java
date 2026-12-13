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
}
