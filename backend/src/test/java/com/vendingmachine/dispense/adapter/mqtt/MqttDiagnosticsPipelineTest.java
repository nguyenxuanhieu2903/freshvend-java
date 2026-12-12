package com.vendingmachine.dispense.adapter.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.vendingmachine.dispense.dto.DeviceEventMessage;
import com.vendingmachine.dispense.dto.DispenseCommandMessage;
import com.vendingmachine.dispense.dto.EventAckMessage;
import org.eclipse.paho.client.mqttv3.IMqttClient;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.Status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MqttDiagnosticsPipelineTest {

    @Test
    void fullPipeline_recordsTelemetryMetricsAndExposesActuatorHealthDetails() {
        MqttProperties props = new MqttProperties();
        props.setBrokerUrl("ssl://broker.emqx.io:8883");
        props.setClientId("backend-vending-001");
        props.setMachineId("VM001");
        props.setCleanSession(false);

        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());

        IMqttClient mockClient = mock(IMqttClient.class);
        when(mockClient.isConnected()).thenReturn(true);

        MqttDeviceAdapter adapter = new MqttDeviceAdapter(props, mapper, mockClient);
        List<DeviceEventMessage> received = new ArrayList<>();
        adapter.setEventListener(received::add);

        // 1. Heartbeat arrives
        String hbJson = "{\"machineId\":\"VM001\",\"firmwareVersion\":\"2.2.0\",\"uptimeSeconds\":900,\"wifiRssi\":-52}";
        adapter.messageArrived("vending/VM001/heartbeat", new MqttMessage(hbJson.getBytes(StandardCharsets.UTF_8)));

        // 2. Outbound command + inbound event + outbound ACK
        DispenseCommandMessage cmd = new DispenseCommandMessage();
        cmd.setCommandId(UUID.randomUUID());
        cmd.setMachineId("VM001");
        cmd.setSlotNumber(1);
        cmd.setExpiresAt(Instant.now().plusSeconds(45));
        adapter.sendDispenseCommand(cmd);

        String evtJson = "{\"eventId\":\"" + UUID.randomUUID() + "\",\"commandId\":\"" + cmd.getCommandId()
                + "\",\"machineId\":\"VM001\",\"eventType\":\"DISPENSE_RESULT\",\"result\":\"SUCCESS\"}";
        adapter.messageArrived("vending/VM001/events", new MqttMessage(evtJson.getBytes(StandardCharsets.UTF_8)));

        EventAckMessage ack = new EventAckMessage();
        ack.setAckId(UUID.randomUUID());
        ack.setEventId(received.get(0).getEventId());
        ack.setMachineId("VM001");
        adapter.sendEventAck(ack);

        // 3. Verify Actuator Health includes full telemetry and metrics
        MqttHealthIndicator indicator = new MqttHealthIndicator(adapter, props);
        Health health = indicator.health();

        assertEquals(Status.UP, health.getStatus());
        assertEquals(true, health.getDetails().get("deviceOnline"));
        assertEquals("2.2.0", health.getDetails().get("firmwareVersion"));
        assertEquals(-52, health.getDetails().get("wifiRssi"));
        assertEquals(900L, health.getDetails().get("uptimeSeconds"));
        assertEquals(1L, health.getDetails().get("commandsPublished"));
        assertEquals(1L, health.getDetails().get("eventsReceived"));
        assertEquals(1L, health.getDetails().get("eventAcksPublished"));
        assertEquals(1L, health.getDetails().get("heartbeatsReceived"));
        assertEquals(0L, health.getDetails().get("malformedPayloads"));
    }
}
