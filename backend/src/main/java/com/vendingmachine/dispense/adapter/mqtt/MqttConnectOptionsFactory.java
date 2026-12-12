package com.vendingmachine.dispense.adapter.mqtt;

import org.eclipse.paho.client.mqttv3.MqttConnectOptions;

/**
 * Factory for building Eclipse Paho MqttConnectOptions from MqttProperties
 * with safe timeout defaults and sanitized broker credentials.
 */
public final class MqttConnectOptionsFactory {

    private MqttConnectOptionsFactory() {
    }

    public static MqttConnectOptions create(MqttProperties properties) {
        if (properties == null) {
            throw new IllegalArgumentException("MqttProperties must not be null");
        }

        MqttConnectOptions options = new MqttConnectOptions();
        options.setAutomaticReconnect(true);
        options.setCleanSession(properties.isCleanSession());
        options.setConnectionTimeout(properties.getEffectiveConnectionTimeoutSeconds());
        options.setKeepAliveInterval(properties.getEffectiveKeepAliveSeconds());

        if (properties.getUsername() != null && !properties.getUsername().isBlank()) {
            options.setUserName(properties.getUsername().trim());
        }
        if (properties.getPassword() != null && !properties.getPassword().isBlank()) {
            options.setPassword(properties.getPassword().trim().toCharArray());
        }

        return options;
    }
}
