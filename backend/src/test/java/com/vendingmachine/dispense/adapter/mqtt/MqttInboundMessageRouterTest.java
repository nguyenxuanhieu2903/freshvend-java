package com.vendingmachine.dispense.adapter.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.vendingmachine.dispense.dto.DeviceEventMessage;
import com.vendingmachine.dispense.dto.HeartbeatMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MqttInboundMessageRouterTest {

    private MqttMetricsTracker metrics;
    private List<String> activities;
    private List<HeartbeatMessage> heartbeats;
    private List<DeviceEventMessage> receivedEvents;
    private MqttInboundMessageRouter router;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        metrics = new MqttMetricsTracker();
        activities = new ArrayList<>();
        heartbeats = new ArrayList<>();
        receivedEvents = new ArrayList<>();

        router = new MqttInboundMessageRouter(
                objectMapper,
                new MqttPayloadValidator(),
                metrics,
                activities::add,
                heartbeats::add,
                () -> receivedEvents::add
        );
    }

    @Test
    void route_dispatchesValidEventToListenerAndRecordsActivity() {
        UUID eventId = UUID.randomUUID();
        String json = "{\"eventId\":\"" + eventId + "\",\"machineId\":\"VM001\",\"eventType\":\"DISPENSE_RESULT\",\"result\":\"SUCCESS\"}";

        router.route("vending/VM001/events", json);

        assertEquals(1, receivedEvents.size());
        assertEquals(eventId, receivedEvents.get(0).getEventId());
        assertEquals(List.of("VM001"), activities);
        assertEquals(1, metrics.snapshot().eventsReceived());
        assertEquals(0, metrics.snapshot().malformedPayloads());
    }

    @Test
    void route_dispatchesValidHeartbeatToRecorder() {
        String json = "{\"machineId\":\"VM001\",\"firmwareVersion\":\"2.1.0\",\"uptimeSeconds\":120,\"wifiRssi\":-55}";

        router.route("vending/VM001/heartbeat", json);

        assertEquals(1, heartbeats.size());
        assertEquals("VM001", heartbeats.get(0).getMachineId());
        assertEquals("2.1.0", heartbeats.get(0).getFirmwareVersion());
    }

    @Test
    void route_isolatesMalformedJsonWithoutThrowing() {
        assertDoesNotThrow(() -> router.route("vending/VM001/events", "{invalid-json"));
        assertDoesNotThrow(() -> router.route("vending/VM001/heartbeat", "{invalid-hb"));

        assertTrue(receivedEvents.isEmpty());
        assertTrue(heartbeats.isEmpty());
        assertEquals(2, metrics.snapshot().malformedPayloads());
    }

    @Test
    void route_ignoresUnhandledTopicsAndNullInputs() {
        assertDoesNotThrow(() -> router.route("vending/VM001/unknown", "{}"));
        assertDoesNotThrow(() -> router.route(null, "{}"));
        assertDoesNotThrow(() -> router.route("vending/VM001/events", null));
        assertTrue(receivedEvents.isEmpty());
    }
}
