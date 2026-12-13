// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Component("jsse_SseEventPublisher")
@Transactional
public class SseEventPublisherImpl implements SseEventPublisher {

    private final SseJournal journal;
    private final ApplicationEventPublisher events;
    private final JsonMapper jsonMapper;
    private Clock clock = Clock.systemUTC();

    public SseEventPublisherImpl(SseJournal journal, ApplicationEventPublisher events,
                                 ObjectProvider<JsonMapper> jsonMapper) {
        this.journal = journal;
        this.events = events;
        this.jsonMapper = jsonMapper.getIfAvailable(() -> JsonMapper.builder().build());
    }

    @Override
    public SseEvent publish(SseEventRequest request) {
        Instant now = clock.instant();
        String payload = toJson(request.getPayload());
        if (request.isTransient()) {
            SseEvent event = new SseEvent(null, now, request.getType(), request.getTenantId(),
                    request.getUserId(), request.getTopic(), payload);
            events.publishEvent(new SseEventCommitted(event));
            return event;
        }
        journal.lockForAppend();
        String key = request.getIdempotencyKey();
        if (key != null) {
            Optional<SseEvent> existing = journal.findByIdempotencyKey(key);
            if (existing.isPresent()) {
                // Already published (and delivered) by an earlier call: no duplicate record, no second delivery.
                return existing.get();
            }
        }
        SseEvent event = journal.append(now, request.getType(), request.getTenantId(), request.getUserId(),
                request.getTopic(), payload, key);
        events.publishEvent(new SseEventCommitted(event));
        return event;
    }

    /** Lets the host publish {@link SseEventRequest} as a Spring application event inside its transaction. */
    @EventListener
    public void onRequest(SseEventRequest request) {
        publish(request);
    }

    void setClock(Clock clock) {
        this.clock = clock;
    }

    private String toJson(@Nullable Object payload) {
        if (payload instanceof SseEventRequest.JsonPayload json) {
            // Validate and compact: a JSON text with line breaks would split the SSE data field.
            return jsonMapper.writeValueAsString(jsonMapper.readTree(json.json()));
        }
        return jsonMapper.writeValueAsString(payload);
    }
}
