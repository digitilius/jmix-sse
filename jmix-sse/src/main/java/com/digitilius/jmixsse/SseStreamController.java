// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code GET} stream {@code text/event-stream} at {@code jmix.sse.path} (default {@code /events}).
 */
@RestController("jsse_SseStreamController")
public class SseStreamController {

    private static final Logger log = LoggerFactory.getLogger(SseStreamController.class);

    private final SseConnectionRegistry registry;
    private final ObjectProvider<SseHostSpi> spi;

    public SseStreamController(SseConnectionRegistry registry, ObjectProvider<SseHostSpi> spi) {
        this.registry = registry;
        this.spi = spi;
    }

    @GetMapping(path = "${jmix.sse.path:/events}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<?> stream(HttpServletRequest request,
                                    @RequestHeader(name = "Last-Event-ID", required = false) @Nullable String lastEventId) {
        SseHostSpi hostSpi = spi.getIfAvailable();
        if (hostSpi == null) {
            log.error("jmix-sse: no SseHostSpi bean in the application, the event stream is disabled");
            return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
        }
        SseSubscriber subscriber = hostSpi.resolveSubscriber(request);
        if (subscriber == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok()
                .header("Cache-Control", "no-cache")
                .header("X-Accel-Buffering", "no")
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .body(registry.open(subscriber, parseId(lastEventId), hostSpi));
    }

    private static @Nullable Long parseId(@Nullable String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return null; // not an id of this journal: start with live events
        }
    }
}
