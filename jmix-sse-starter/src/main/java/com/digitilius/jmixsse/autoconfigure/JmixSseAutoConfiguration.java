// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse.autoconfigure;

import com.digitilius.jmixsse.JmixSseConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Import;

/**
 * Spring Boot auto-configuration that plugs the jmix-sse module into a Jmix application.
 */
@AutoConfiguration
@Import(JmixSseConfiguration.class)
public class JmixSseAutoConfiguration {
}
