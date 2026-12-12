package com.vendingmachine.dispense.adapter.mqtt;

import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MqttConnectOptionsFactoryTest {

    @Test
    void create_appliesPersistentSessionAutoReconnectAndTrimmedCredentials() {
        MqttProperties props = new MqttProperties();
        props.setCleanSession(false);
        props.setConnectionTimeoutSeconds(25);
        props.setKeepAliveSeconds(45);
        props.setUsername("  backend-vm001  ");
        props.setPassword("  secret-pass  ");

        MqttConnectOptions options = MqttConnectOptionsFactory.create(props);

        assertTrue(options.isAutomaticReconnect());
        assertFalse(options.isCleanSession());
        assertEquals(25, options.getConnectionTimeout());
        assertEquals(45, options.getKeepAliveInterval());
        assertEquals("backend-vm001", options.getUserName());
        assertArrayEquals("secret-pass".toCharArray(), options.getPassword());
    }

    @Test
    void create_usesSafeDefaultsWhenTimeoutsAreInvalidAndCredentialsBlank() {
        MqttProperties props = new MqttProperties();
        props.setConnectionTimeoutSeconds(0);
        props.setKeepAliveSeconds(-10);
        props.setUsername("   ");
        props.setPassword("   ");

        MqttConnectOptions options = MqttConnectOptionsFactory.create(props);

        assertEquals(30, options.getConnectionTimeout());
        assertEquals(60, options.getKeepAliveInterval());
        assertNull(options.getUserName());
        assertNull(options.getPassword());
    }

    @Test
    void create_rejectsNullProperties() {
        assertThrows(IllegalArgumentException.class, () -> MqttConnectOptionsFactory.create(null));
    }
}
