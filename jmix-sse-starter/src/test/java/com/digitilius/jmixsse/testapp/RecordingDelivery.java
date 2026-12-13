// Copyright 2026 Stanislav Makarov and contributors
// SPDX-License-Identifier: Apache-2.0

package com.digitilius.jmixsse.testapp;

import com.digitilius.jmixsse.SseEvent;
import com.digitilius.jmixsse.SseEventDelivery;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestComponent;

/** Records events handed over for delivery after commit. */
@TestComponent
public class RecordingDelivery implements SseEventDelivery {

    private final List<SseEvent> delivered = new CopyOnWriteArrayList<>();

    @Override
    public void deliver(SseEvent event) {
        delivered.add(event);
    }

    public List<SseEvent> delivered() {
        return delivered;
    }

    public void clear() {
        delivered.clear();
    }
}
