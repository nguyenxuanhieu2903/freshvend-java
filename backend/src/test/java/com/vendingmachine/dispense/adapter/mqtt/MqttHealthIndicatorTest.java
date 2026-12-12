package com.vendingmachine.dispense.adapter.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.eclipse.paho.client.mqttv3.IMqttClient;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.Status;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MqttHealthIndicatorTest {

    private MqttProperties properties;
    private MqttDeviceAdapter adapter;
    private MqttHealthIndicator indicator;

    @BeforeEach
    void setUp() {
        properties = new MqttProperties();
        properties.setBrokerUrl("ssl://broker.emqx.io:8883");
        properties.setClientId("backend-vending-001");
        properties.setMachineId("VM001");
        properties.setCleanSession(false);

        adapter = mock(MqttDeviceAdapter.class);
        indicator = new MqttHealthIndicator(adapter, properties);
    }

    @Test
    void health_returnsUpWithFullDetails_whenBrokerConnectedAndDeviceOnline() {
        Instant now = Instant.now();
        when(adapter.isConnected()).thenReturn(true);
        when(adapter.isDeviceOnline("VM001")).thenReturn(true);
        when(adapter.getReconnectAttempts()).thenReturn(2L);
        when(adapter.getLastConnectedAt()).thenReturn(now);
        when(adapter.getLastHeartbeatTime("VM001")).thenReturn(now);

        Health health = indicator.health();

        assertEquals(Status.UP, health.getStatus());
        assertEquals("ssl://broker.emqx.io:8883", health.getDetails().get("brokerUrl"));
        assertEquals("VM001", health.getDetails().get("machineId"));
        assertEquals(true, health.getDetails().get("brokerConnected"));
        assertEquals(true, health.getDetails().get("deviceOnline"));
        assertEquals(2L, health.getDetails().get("reconnectAttempts"));
        assertEquals(now.toString(), health.getDetails().get("lastConnectedAt"));
        assertEquals(now.toString(), health.getDetails().get("lastHeartbeatAt"));
    }

    @Test
    void health_returnsUpWithDeviceOffline_whenBrokerConnectedButNoHeartbeat() {
        when(adapter.isConnected()).thenReturn(true);
        when(adapter.isDeviceOnline("VM001")).thenReturn(false);
        when(adapter.getReconnectAttempts()).thenReturn(1L);

        Health health = indicator.health();

        assertEquals(Status.UP, health.getStatus());
        assertEquals(true, health.getDetails().get("brokerConnected"));
        assertEquals(false, health.getDetails().get("deviceOnline"));
        assertNull(health.getDetails().get("lastHeartbeatAt"));
    }

    @Test
    void health_returnsDown_whenBrokerDisconnected() {
        when(adapter.isConnected()).thenReturn(false);
        when(adapter.getReconnectAttempts()).thenReturn(5L);

        Health health = indicator.health();

        assertEquals(Status.DOWN, health.getStatus());
        assertEquals(false, health.getDetails().get("brokerConnected"));
        assertEquals(false, health.getDetails().get("deviceOnline"));
        verify(adapter, never()).isDeviceOnline(anyString());
    }

    @Test
    void mqttProperties_clampsInvalidNonPositiveTimeoutsToSafeDefaults() {
        MqttProperties props = new MqttProperties();
        props.setConnectionTimeoutSeconds(0);
        props.setKeepAliveSeconds(-5);
        props.setHeartbeatTimeoutSeconds(0);
        props.setReconnectIntervalSeconds(-1);
        props.setMachineId("   ");

        assertEquals(30, props.getEffectiveConnectionTimeoutSeconds());
        assertEquals(60, props.getEffectiveKeepAliveSeconds());
        assertEquals(120, props.getEffectiveHeartbeatTimeoutSeconds());
        assertEquals(10, props.getEffectiveReconnectIntervalSeconds());
        assertEquals("VM001", props.getEffectiveMachineId());
    }

    @Test
    void messageArrived_ignoresNullTopicOrNullMessageSafely() {
        IMqttClient mockClient = mock(IMqttClient.class);
        MqttDeviceAdapter realAdapter = new MqttDeviceAdapter(properties, new ObjectMapper(), mockClient);

        assertDoesNotThrow(() -> realAdapter.messageArrived(null, new MqttMessage()));
        assertDoesNotThrow(() -> realAdapter.messageArrived("vending/VM001/events", null));
    }
}
