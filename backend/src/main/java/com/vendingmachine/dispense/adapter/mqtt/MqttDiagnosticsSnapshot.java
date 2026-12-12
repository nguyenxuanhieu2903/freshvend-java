package com.vendingmachine.dispense.adapter.mqtt;

import com.vendingmachine.dispense.dto.HeartbeatMessage;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Immutable diagnostic snapshot combining broker connection state,
 * machine presence/telemetry, and runtime MQTT metrics for Actuator health reporting.
 */
public record MqttDiagnosticsSnapshot(
        String brokerUrl,
        String clientId,
        String machineId,
        boolean brokerConnected,
        boolean deviceOnline,
        boolean cleanSession,
        long reconnectAttempts,
        Instant lastConnectedAt,
        Instant lastHeartbeatAt,
        String firmwareVersion,
        Integer wifiRssi,
        Long uptimeSeconds,
        MqttMetricsTracker.Snapshot metrics
) {

    public static MqttDiagnosticsSnapshot from(MqttDeviceAdapter adapter, MqttProperties properties) {
        boolean connected = adapter.isConnected();
        String targetMachine = properties.getEffectiveMachineId();
        boolean online = connected && adapter.isDeviceOnline(targetMachine);
        HeartbeatMessage hb = adapter.getLastHeartbeatMessage(targetMachine);

        return new MqttDiagnosticsSnapshot(
                properties.getBrokerUrl(),
                properties.getClientId(),
                targetMachine,
                connected,
                online,
                properties.isCleanSession(),
                adapter.getReconnectAttempts(),
                adapter.getLastConnectedAt(),
                adapter.getLastHeartbeatTime(targetMachine),
                hb != null ? hb.getFirmwareVersion() : null,
                hb != null ? hb.getWifiRssi() : null,
                hb != null ? hb.getUptimeSeconds() : null,
                adapter.getMetricsSnapshot()
        );
    }

    public Map<String, Object> toHealthDetails() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("brokerUrl", brokerUrl);
        details.put("clientId", clientId);
        details.put("machineId", machineId);
        details.put("brokerConnected", brokerConnected);
        details.put("deviceOnline", deviceOnline);
        details.put("cleanSession", cleanSession);
        details.put("reconnectAttempts", reconnectAttempts);
        if (lastConnectedAt != null) {
            details.put("lastConnectedAt", lastConnectedAt.toString());
        }
        if (lastHeartbeatAt != null) {
            details.put("lastHeartbeatAt", lastHeartbeatAt.toString());
        }
        if (firmwareVersion != null) {
            details.put("firmwareVersion", firmwareVersion);
        }
        if (wifiRssi != null) {
            details.put("wifiRssi", wifiRssi);
        }
        if (uptimeSeconds != null) {
            details.put("uptimeSeconds", uptimeSeconds);
        }
        if (metrics != null) {
            details.put("commandsPublished", metrics.commandsPublished());
            details.put("eventAcksPublished", metrics.eventAcksPublished());
            details.put("eventsReceived", metrics.eventsReceived());
            details.put("heartbeatsReceived", metrics.heartbeatsReceived());
            details.put("malformedPayloads", metrics.malformedPayloads());
            details.put("publishFailures", metrics.publishFailures());
        }
        return details;
    }
}
