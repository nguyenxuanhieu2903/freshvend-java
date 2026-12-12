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
        MqttDiagnosticsSnapshot snapshot = MqttDiagnosticsSnapshot.from(mqttDeviceAdapter, mqttProperties);
        Health.Builder builder = snapshot.brokerConnected() ? Health.up() : Health.down();
        builder.withDetails(snapshot.toHealthDetails());
        return builder.build();
    }
}
