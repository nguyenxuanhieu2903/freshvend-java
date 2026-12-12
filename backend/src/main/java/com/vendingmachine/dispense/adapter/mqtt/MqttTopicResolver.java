package com.vendingmachine.dispense.adapter.mqtt;

/**
 * Centralizes MQTT topic resolution according to docs/MQTT_CONTRACT.md §3
 * and protects against invalid machine IDs containing MQTT wildcards or separators.
 */
public final class MqttTopicResolver {

    private static final String PREFIX = "vending/";

    private MqttTopicResolver() {
    }

    public static String sanitizeMachineId(String machineId, String fallbackMachineId) {
        String candidate = (machineId != null && !machineId.isBlank()) ? machineId.trim() : fallbackMachineId;
        if (candidate == null || candidate.isBlank()) {
            throw new IllegalArgumentException("machineId must not be blank");
        }
        if (candidate.contains("+") || candidate.contains("#") || candidate.contains("/")) {
            throw new IllegalArgumentException("machineId contains forbidden MQTT topic characters: " + candidate);
        }
        return candidate;
    }

    public static String commandsTopic(String machineId) {
        return PREFIX + sanitizeMachineId(machineId, null) + "/commands";
    }

    public static String eventsTopic(String machineId) {
        return PREFIX + sanitizeMachineId(machineId, null) + "/events";
    }

    public static String eventsAckTopic(String machineId) {
        return PREFIX + sanitizeMachineId(machineId, null) + "/events/ack";
    }

    public static String heartbeatTopic(String machineId) {
        return PREFIX + sanitizeMachineId(machineId, null) + "/heartbeat";
    }
}
