// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse.testapp;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitilius.jmixsse.JmixSseConfiguration;
import io.jmix.core.JmixModules;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

@SpringBootTest
class StarterContextTest {

    @Autowired
    ApplicationContext context;

    @Autowired
    JmixModules modules;

    @Test
    void starterRegistersJmixModule() {
        assertThat(context.getBeansOfType(JmixSseConfiguration.class)).hasSize(1);
        assertThat(modules.get(JmixSseConfiguration.class.getPackageName())).isNotNull();
    }
}
