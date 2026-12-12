package com.vendingmachine.dispense.adapter.mqtt;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe runtime metrics tracker for the MQTT gateway adapter.
 */
public class MqttMetricsTracker {

    private final AtomicLong commandsPublished = new AtomicLong(0);
    private final AtomicLong eventAcksPublished = new AtomicLong(0);
    private final AtomicLong eventsReceived = new AtomicLong(0);
    private final AtomicLong heartbeatsReceived = new AtomicLong(0);
    private final AtomicLong malformedPayloads = new AtomicLong(0);
    private final AtomicLong publishFailures = new AtomicLong(0);

    public record Snapshot(
            long commandsPublished,
            long eventAcksPublished,
            long eventsReceived,
            long heartbeatsReceived,
            long malformedPayloads,
            long publishFailures
    ) {
    }

    public void recordCommandPublished() {
        commandsPublished.incrementAndGet();
    }

    public void recordEventAckPublished() {
        eventAcksPublished.incrementAndGet();
    }

    public void recordEventReceived() {
        eventsReceived.incrementAndGet();
    }

    public void recordHeartbeatReceived() {
        heartbeatsReceived.incrementAndGet();
    }

    public void recordMalformedPayload() {
        malformedPayloads.incrementAndGet();
    }

    public void recordPublishFailure() {
        publishFailures.incrementAndGet();
    }

    public Snapshot snapshot() {
        return new Snapshot(
                commandsPublished.get(),
                eventAcksPublished.get(),
                eventsReceived.get(),
                heartbeatsReceived.get(),
                malformedPayloads.get(),
                publishFailures.get()
        );
    }
}
