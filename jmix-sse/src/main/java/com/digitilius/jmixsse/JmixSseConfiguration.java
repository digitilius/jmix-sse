// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import io.jmix.core.CoreConfiguration;
import io.jmix.core.annotation.JmixModule;
import io.jmix.data.DataConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/**
 * Jmix module configuration of the jmix-sse addon.
 * <p>
 * The module base package is {@code com.digitilius.jmixsse}; Jmix picks up the addon's Liquibase changelog from
 * {@code com/digitilius/jmixsse/liquibase/changelog.xml}.
 */
@Configuration
@ComponentScan
@ConfigurationPropertiesScan
@JmixModule(dependsOn = {CoreConfiguration.class, DataConfiguration.class})
public class JmixSseConfiguration {
}
