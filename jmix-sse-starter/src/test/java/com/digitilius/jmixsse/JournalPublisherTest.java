// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import static org.assertj.core.api.Assertions.assertThat;

import com.digitilius.jmixsse.testapp.PostgresIntegrationTest;
import com.digitilius.jmixsse.testapp.RecordingDelivery;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

class JournalPublisherTest extends PostgresIntegrationTest {

    @Autowired
    SseEventPublisher publisher;

    @Autowired
    SseJournal journal;

    @Autowired
    SseJournalCleaner cleaner;

    @Autowired
    RecordingDelivery delivery;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    ApplicationEventPublisher springEvents;

    @Autowired
    DataSource dataSource;

    @BeforeEach
    void setUp() {
        delivery.clear();
    }

    @Test
    void publishedEventIsStoredAndDeliveredAfterCommit() {
        SseEvent event = tx.execute(status -> {
            SseEvent e = publisher.publish(SseEventRequest.builder("article.changed")
                    .tenant("alpha").topic("articles").payload(Map.of("articleId", "42")).build());
            assertThat(delivery.delivered()).as("nothing is delivered before commit").isEmpty();
            return e;
        });

        assertThat(event.id()).isNotNull();
        assertThat(journal.findById(event.id())).hasValueSatisfying(stored -> {
            assertThat(stored.type()).isEqualTo("article.changed");
            assertThat(stored.tenantId()).isEqualTo("alpha");
            assertThat(stored.topic()).isEqualTo("articles");
            assertThat(stored.payload()).isEqualTo("{\"articleId\":\"42\"}");
        });
        assertThat(delivery.delivered()).extracting(SseEvent::id).containsExactly(event.id());
    }

    @Test
    void sameIdempotencyKeyDoesNotDuplicate() {
        String key = UUID.randomUUID().toString();
        SseEventRequest request = SseEventRequest.builder("task.created").user("alice")
                .payloadJson("{}").idempotencyKey(key).build();

        SseEvent first = publisher.publish(request);
        SseEvent second = publisher.publish(request);

        assertThat(second.id()).isEqualTo(first.id());
        assertThat(new JdbcTemplate(dataSource).queryForObject(
                "select count(*) from JSSE_EVENT where IDEMPOTENCY_KEY = ?", Integer.class, key)).isEqualTo(1);
        assertThat(delivery.delivered()).extracting(SseEvent::id).containsExactly(first.id());
    }

    @Test
    void rolledBackTransactionStoresAndDeliversNothing() {
        SseEvent event = tx.execute(status -> {
            SseEvent e = publisher.publish(SseEventRequest.builder("article.changed").payloadJson("{}").build());
            status.setRollbackOnly();
            return e;
        });

        assertThat(journal.findById(event.id())).isEmpty();
        assertThat(delivery.delivered()).isEmpty();
    }

    @Test
    void transientEventIsDeliveredButNotStored() {
        long lastId = lastId();

        SseEvent event = publisher.publish(SseEventRequest.builder("chat.delta").user("alice")
                .payloadJson("{\"text\":\"hi\"}").transientEvent(true).build());

        assertThat(event.id()).isNull();
        assertThat(event.isTransient()).isTrue();
        assertThat(journal.findAfter(lastId, 10)).isEmpty();
        assertThat(delivery.delivered()).containsExactly(event);
    }

    @Test
    void springEventPublicationGoesThroughPublisher() {
        long lastId = lastId();

        tx.executeWithoutResult(status -> springEvents.publishEvent(
                SseEventRequest.builder("office.changed").tenant("beta").payloadJson("{}").build()));

        assertThat(journal.findAfter(lastId, 10)).extracting(SseEvent::type).containsExactly("office.changed");
        assertThat(delivery.delivered()).hasSize(1);
    }

    @Test
    void concurrentAppendsCommitInIdOrder() throws Exception {
        CountDownLatch firstAppended = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);

        CompletableFuture<SseEvent> first = CompletableFuture.supplyAsync(() -> tx.execute(status -> {
            SseEvent e = publisher.publish(SseEventRequest.builder("first").payloadJson("{}").build());
            firstAppended.countDown();
            await(releaseFirst);
            return e;
        }));
        assertThat(firstAppended.await(10, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<SseEvent> second = CompletableFuture.supplyAsync(() -> tx.execute(status ->
                publisher.publish(SseEventRequest.builder("second").payloadJson("{}").build())));

        // The second append waits for the advisory lock held by the first, still open transaction.
        try {
            second.get(700, TimeUnit.MILLISECONDS);
            throw new AssertionError("second append did not wait for the first transaction");
        } catch (TimeoutException expected) {
            // expected
        }
        releaseFirst.countDown();

        SseEvent firstEvent = first.get(10, TimeUnit.SECONDS);
        SseEvent secondEvent = second.get(10, TimeUnit.SECONDS);
        assertThat(secondEvent.id()).isGreaterThan(firstEvent.id());
        assertThat(delivery.delivered()).extracting(SseEvent::id).containsExactly(firstEvent.id(), secondEvent.id());
    }

    @Test
    void cleanerDeletesRecordsOlderThanRetention() {
        SseEvent old = publisher.publish(SseEventRequest.builder("old").payloadJson("{}").build());
        SseEvent fresh = publisher.publish(SseEventRequest.builder("fresh").payloadJson("{}").build());
        new JdbcTemplate(dataSource).update("update JSSE_EVENT set CREATED_AT = ? where ID = ?",
                OffsetDateTime.ofInstant(Instant.now().minus(25, ChronoUnit.HOURS), ZoneOffset.UTC), old.id());

        assertThat(cleaner.purgeExpired()).isGreaterThanOrEqualTo(1);

        assertThat(journal.findById(old.id())).isEmpty();
        assertThat(journal.findById(fresh.id())).isPresent();
    }

    private long lastId() {
        Long id = new JdbcTemplate(dataSource).queryForObject("select max(ID) from JSSE_EVENT", Long.class);
        return id == null ? 0 : id;
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
