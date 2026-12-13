// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitilius.jmixsse.testapp.PostgresIntegrationTest;
import com.digitilius.jmixsse.testapp.SseTestClient;
import com.digitilius.jmixsse.testapp.SseTestClient.Frame;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;

class SseStreamTest extends PostgresIntegrationTest {

    static final String PATH = "/api/v1/events";

    @LocalServerPort
    int port;

    @Autowired
    SseEventPublisher publisher;

    @Autowired
    SseConnectionRegistry registry;

    @Test
    void requestWithoutAuthorizationIsRejected() throws Exception {
        try (SseTestClient client = SseTestClient.connect(port, PATH, null, null)) {
            assertThat(client.status()).isEqualTo(401);
        }
    }

    @Test
    void twoEventsArriveInIdOrder() throws Exception {
        String tenant = uniqueTenant();
        try (SseTestClient alice = open("alice", tenant, null)) {
            SseEvent first = publish("first", tenant, "{\"n\":1}");
            SseEvent second = publish("second", tenant, "{\"n\":2}");

            Frame f1 = alice.nextEvent(5000);
            Frame f2 = alice.nextEvent(5000);
            assertThat(f1).isEqualTo(new Frame(String.valueOf(first.id()), "first", "{\"n\":1}", null));
            assertThat(f2).isEqualTo(new Frame(String.valueOf(second.id()), "second", "{\"n\":2}", null));
        }
    }

    @Test
    void reconnectReplaysMissedVisibleEventsOnly() throws Exception {
        String alpha = uniqueTenant();
        String beta = uniqueTenant();
        SseEvent seen;
        try (SseTestClient alice = open("alice", alpha, null)) {
            seen = publish("seen", alpha, "{}");
            assertThat(alice.nextEvent(5000).id()).isEqualTo(String.valueOf(seen.id()));
        }

        SseEvent missed = publish("missed", alpha, "{}");
        publish("other-tenant", beta, "{}");
        publish("denied", alpha, "{\"deniedFor\":\"alice\"}");
        publisher.publish(SseEventRequest.builder("transient").tenant(alpha).payloadJson("{}")
                .transientEvent(true).build());

        try (SseTestClient alice = open("alice", alpha, String.valueOf(seen.id()))) {
            Frame replayed = alice.nextEvent(5000);
            assertThat(replayed.id()).isEqualTo(String.valueOf(missed.id()));
            assertThat(replayed.event()).isEqualTo("missed");

            SseEvent live = publish("live", alpha, "{}");
            Frame next = alice.nextEvent(5000);
            assertThat(next.event()).as("nothing else replayed before the live event").isEqualTo("live");
            assertThat(next.id()).isEqualTo(String.valueOf(live.id()));
        }
    }

    @Test
    void otherTenantAndDeniedEventsAreNotDeliveredLive() throws Exception {
        String alpha = uniqueTenant();
        String beta = uniqueTenant();
        try (SseTestClient bob = open("bob", beta, null); SseTestClient alice = open("alice", alpha, null)) {
            publish("alpha-only", alpha, "{}");
            publish("denied", beta, "{\"deniedFor\":\"bob\"}");
            publish("beta-marker", beta, "{}");

            assertThat(bob.nextEvent(5000).event()).isEqualTo("beta-marker");
            assertThat(alice.nextEvent(5000).event()).isEqualTo("alpha-only");
        }
    }

    @Test
    void unknownLastEventIdStartsWithLiveEvents() throws Exception {
        String tenant = uniqueTenant();
        try (SseTestClient alice = open("alice", tenant, "999999999")) {
            assertThat(alice.status()).isEqualTo(200);
            publish("live", tenant, "{}");
            assertThat(alice.nextEvent(5000).event()).isEqualTo("live");
        }
    }

    @Test
    void heartbeatCommentIsSent() throws Exception {
        try (SseTestClient alice = open("alice", uniqueTenant(), null)) {
            assertThat(alice.nextComment("ping", 3000)).isNotNull();
            assertThat(alice.nextComment("ping", 3000)).isNotNull();
        }
    }

    @Test
    void streamClosesAtTokenExpiry() throws Exception {
        try (SseTestClient alice = SseTestClient.connect(port, PATH, "alice:" + uniqueTenant() + ":700", null)) {
            assertThat(alice.status()).isEqualTo(200);
            assertThat(alice.awaitEnd(5000)).isTrue();
        }
    }

    @Test
    void connectionsOverTheLimitCloseTheOldest() throws Exception {
        String user = "carol-" + UUID.randomUUID();
        String tenant = uniqueTenant();
        List<SseTestClient> clients = new ArrayList<>();
        try {
            for (int i = 0; i < 6; i++) {
                clients.add(open(user, tenant, null));
                Thread.sleep(20);
            }
            assertThat(clients.get(0).awaitEnd(5000)).isTrue();
            assertThat(registry.connectionCount(user)).isEqualTo(5);
        } finally {
            clients.forEach(SseTestClient::close);
        }
    }

    private SseTestClient open(String user, String tenant, String lastEventId) throws Exception {
        SseTestClient client = SseTestClient.connect(port, PATH, user + ":" + tenant, lastEventId);
        assertThat(client.status()).isEqualTo(200);
        assertThat(client.nextComment("connected", 5000)).isNotNull();
        return client;
    }

    private SseEvent publish(String type, String tenant, String json) {
        return publisher.publish(SseEventRequest.builder(type).tenant(tenant).payloadJson(json).build());
    }

    private static String uniqueTenant() {
        return "t-" + UUID.randomUUID();
    }
}
