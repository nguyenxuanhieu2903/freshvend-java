package com.vendingmachine.dispense.adapter.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.vendingmachine.dispense.dto.DispenseCommandMessage;
import com.vendingmachine.dispense.dto.EventAckMessage;
import com.vendingmachine.dispense.dto.HeartbeatMessage;
import org.eclipse.paho.client.mqttv3.IMqttClient;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class MqttMetricsAndOnlineCheckTest {

    private MqttProperties properties;
    private ObjectMapper objectMapper;
    private IMqttClient mockClient;
    private MqttDeviceAdapter adapter;

    @BeforeEach
    void setUp() {
        properties = new MqttProperties();
        properties.setMachineId("VM001");
        properties.setHeartbeatTimeoutSeconds(120);
        properties.setRequireHeartbeatForOnline(true);

        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());

        mockClient = mock(IMqttClient.class);
        when(mockClient.isConnected()).thenReturn(true);
        adapter = new MqttDeviceAdapter(properties, objectMapper, mockClient);
    }

    @Test
    void metricsTracker_countsCommandsAcksEventsHeartbeatsAndMalformedPayloads() throws Exception {
        DispenseCommandMessage cmd = new DispenseCommandMessage();
        cmd.setCommandId(UUID.randomUUID());
        cmd.setMachineId("VM001");
        cmd.setSlotNumber(1);
        cmd.setExpiresAt(Instant.now().plusSeconds(45));
        adapter.sendDispenseCommand(cmd);

        EventAckMessage ack = new EventAckMessage();
        ack.setAckId(UUID.randomUUID());
        ack.setEventId(UUID.randomUUID());
        ack.setMachineId("VM001");
        adapter.sendEventAck(ack);

        HeartbeatMessage hb = new HeartbeatMessage();
        hb.setMachineId("VM001");
        hb.setFirmwareVersion("2.0.0");
        adapter.recordHeartbeat(hb);

        String validEventJson = "{\"eventId\":\"" + UUID.randomUUID() + "\",\"machineId\":\"VM001\",\"eventType\":\"COMMAND_ACCEPTED\"}";
        adapter.messageArrived("vending/VM001/events", new MqttMessage(validEventJson.getBytes(StandardCharsets.UTF_8)));
        adapter.messageArrived("vending/VM001/events", new MqttMessage("{broken-json".getBytes(StandardCharsets.UTF_8)));

        MqttMetricsTracker.Snapshot snap = adapter.getMetricsSnapshot();
        assertEquals(1, snap.commandsPublished());
        assertEquals(1, snap.eventAcksPublished());
        assertEquals(1, snap.heartbeatsReceived());
        assertEquals(1, snap.eventsReceived());
        assertEquals(1, snap.malformedPayloads());
        assertEquals(0, snap.publishFailures());
    }

    @Test
    void metricsTracker_incrementsPublishFailureWhenBrokerThrows() throws Exception {
        doThrow(new MqttException(MqttException.REASON_CODE_CLIENT_NOT_CONNECTED))
                .when(mockClient).publish(anyString(), any(MqttMessage.class));

        EventAckMessage ack = new EventAckMessage();
        ack.setAckId(UUID.randomUUID());
        ack.setEventId(UUID.randomUUID());
        ack.setMachineId("VM001");
        adapter.sendEventAck(ack);

        assertEquals(1, adapter.getMetricsSnapshot().publishFailures());
    }

    @Test
    void isDeviceOnline_staysTrueWhenRecentEventArrivedEvenIfHeartbeatWindowWasShort() {
        properties.setHeartbeatTimeoutSeconds(120);
        String eventJson = "{\"eventId\":\"" + UUID.randomUUID() + "\",\"machineId\":\"VM001\",\"eventType\":\"COMMAND_ACCEPTED\"}";
        adapter.messageArrived("vending/VM001/events", new MqttMessage(eventJson.getBytes(StandardCharsets.UTF_8)));

        assertTrue(adapter.isDeviceOnline("VM001"));
    }
}
