package com.vendingmachine.dispense.adapter.mqtt;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Spring Boot Actuator HealthIndicator for monitoring MQTT broker connectivity
 * and target vending machine presence when MQTT mode is enabled.
 */
@Component("mqttBroker")
@ConditionalOnProperty(name = "app.mqtt.enabled", havingValue = "true")
public class MqttHealthIndicator implements HealthIndicator {

    private final MqttDeviceAdapter mqttDeviceAdapter;
    private final MqttProperties mqttProperties;

    public MqttHealthIndicator(MqttDeviceAdapter mqttDeviceAdapter, MqttProperties mqttProperties) {
        this.mqttDeviceAdapter = mqttDeviceAdapter;
        this.mqttProperties = mqttProperties;
    }

    @Override
    public Health health() {
        boolean brokerConnected = mqttDeviceAdapter.isConnected();
        String machineId = mqttProperties.getEffectiveMachineId();
        boolean deviceOnline = brokerConnected && mqttDeviceAdapter.isDeviceOnline(machineId);

        Health.Builder builder = brokerConnected ? Health.up() : Health.down();
        builder.withDetail("brokerUrl", mqttProperties.getBrokerUrl())
                .withDetail("clientId", mqttProperties.getClientId())
                .withDetail("machineId", machineId)
                .withDetail("brokerConnected", brokerConnected)
                .withDetail("deviceOnline", deviceOnline)
                .withDetail("cleanSession", mqttProperties.isCleanSession())
                .withDetail("reconnectAttempts", mqttDeviceAdapter.getReconnectAttempts());

        Instant lastConnectedAt = mqttDeviceAdapter.getLastConnectedAt();
        if (lastConnectedAt != null) {
            builder.withDetail("lastConnectedAt", lastConnectedAt.toString());
        }

        Instant lastHeartbeatAt = mqttDeviceAdapter.getLastHeartbeatTime(machineId);
        if (lastHeartbeatAt != null) {
            builder.withDetail("lastHeartbeatAt", lastHeartbeatAt.toString());
        }

        return builder.build();
    }
}
