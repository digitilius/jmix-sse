// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse.testapp;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Base class of integration tests on a real PostgreSQL: one container per test JVM on a random host port,
 * removed by Testcontainers when the JVM exits. The web server also listens on a random port.
 */
@SpringBootTest(
        classes = TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "jmix.sse.path=/api/v1/events",
                "jmix.sse.heartbeat-interval=300ms"
        })
@Import({RecordingDelivery.class, TestHostSpi.class})
public abstract class PostgresIntegrationTest {

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("main.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("main.datasource.username", POSTGRES::getUsername);
        registry.add("main.datasource.password", POSTGRES::getPassword);
    }
}
