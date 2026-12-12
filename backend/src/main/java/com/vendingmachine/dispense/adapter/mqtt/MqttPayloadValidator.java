package com.vendingmachine.dispense.adapter.mqtt;

import com.vendingmachine.dispense.dto.DeviceEventMessage;
import com.vendingmachine.dispense.dto.DispenseCommandMessage;
import com.vendingmachine.dispense.dto.EventAckMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;

/**
 * Validates outbound MQTT commands/ACKs and inbound ESP32 events
 * against the FreshVend MQTT contract constraints.
 */
public class MqttPayloadValidator {

    private static final Logger log = LoggerFactory.getLogger(MqttPayloadValidator.class);
    public static final int MIN_SLOT = 1;
    public static final int MAX_SLOT = 3;

    public boolean validateOutboundCommand(DispenseCommandMessage command) {
        if (command == null) {
            log.warn("[MQTT VALIDATOR] Outbound command is null");
            return false;
        }
        if (command.getCommandId() == null) {
            log.warn("[MQTT VALIDATOR] Outbound command missing commandId");
            return false;
        }
        if (command.getSlotNumber() == null || command.getSlotNumber() < MIN_SLOT || command.getSlotNumber() > MAX_SLOT) {
            log.warn("[MQTT VALIDATOR] Outbound command {} has invalid slotNumber: {}",
                    command.getCommandId(), command.getSlotNumber());
            return false;
        }
        if (command.getExpiresAt() != null && command.getExpiresAt().isBefore(Instant.now())) {
            log.warn("[MQTT VALIDATOR] Outbound command {} is already expired (expiresAt={})",
                    command.getCommandId(), command.getExpiresAt());
            return false;
        }
        return true;
    }

    public boolean validateOutboundAck(EventAckMessage ack) {
        if (ack == null) {
            log.warn("[MQTT VALIDATOR] Outbound EVENT_ACK is null");
            return false;
        }
        if (ack.getEventId() == null) {
            log.warn("[MQTT VALIDATOR] Outbound EVENT_ACK missing eventId");
            return false;
        }
        return true;
    }

    public boolean validateInboundEvent(DeviceEventMessage event) {
        if (event == null) {
            log.warn("[MQTT VALIDATOR] Inbound device event is null");
            return false;
        }
        if (event.getEventId() == null) {
            log.warn("[MQTT VALIDATOR] Inbound device event missing eventId");
            return false;
        }
        if (event.getEventType() == null || event.getEventType().isBlank()) {
            log.warn("[MQTT VALIDATOR] Inbound device event {} missing eventType", event.getEventId());
            return false;
        }
        return true;
    }
}
