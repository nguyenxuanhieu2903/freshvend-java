package com.vendingmachine.dispense.adapter.mqtt;

import com.vendingmachine.dispense.dto.DeviceEventMessage;
import com.vendingmachine.dispense.dto.DispenseCommandMessage;
import com.vendingmachine.dispense.dto.EventAckMessage;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MqttTopicResolverAndValidatorTest {

    private final MqttPayloadValidator validator = new MqttPayloadValidator();

    @Test
    void topicResolver_buildsAllFourContractTopics() {
        assertEquals("vending/VM001/commands", MqttTopicResolver.commandsTopic("VM001"));
        assertEquals("vending/VM001/events", MqttTopicResolver.eventsTopic("VM001"));
        assertEquals("vending/VM001/events/ack", MqttTopicResolver.eventsAckTopic("VM001"));
        assertEquals("vending/VM001/heartbeat", MqttTopicResolver.heartbeatTopic("VM001"));
    }

    @Test
    void topicResolver_rejectsWildcardsAndSlashInjection() {
        assertThrows(IllegalArgumentException.class, () -> MqttTopicResolver.commandsTopic("VM001/+"));
        assertThrows(IllegalArgumentException.class, () -> MqttTopicResolver.eventsTopic("#"));
        assertThrows(IllegalArgumentException.class, () -> MqttTopicResolver.heartbeatTopic("a/b"));
        assertThrows(IllegalArgumentException.class, () -> MqttTopicResolver.sanitizeMachineId("  ", null));
    }

    @Test
    void topicResolver_usesFallbackWhenMachineIdIsBlank() {
        assertEquals("VM001", MqttTopicResolver.sanitizeMachineId("  ", "VM001"));
    }

    @Test
    void validator_acceptsValidOutboundCommand() {
        DispenseCommandMessage cmd = new DispenseCommandMessage();
        cmd.setCommandId(UUID.randomUUID());
        cmd.setMachineId("VM001");
        cmd.setSlotNumber(2);
        cmd.setExpiresAt(Instant.now().plusSeconds(45));

        assertTrue(validator.validateOutboundCommand(cmd));
    }

    @Test
    void validator_rejectsInvalidSlotOrExpiredCommand() {
        DispenseCommandMessage badSlot = new DispenseCommandMessage();
        badSlot.setCommandId(UUID.randomUUID());
        badSlot.setSlotNumber(5);
        assertFalse(validator.validateOutboundCommand(badSlot));

        DispenseCommandMessage expired = new DispenseCommandMessage();
        expired.setCommandId(UUID.randomUUID());
        expired.setSlotNumber(1);
        expired.setExpiresAt(Instant.now().minusSeconds(10));
        assertFalse(validator.validateOutboundCommand(expired));
    }

    @Test
    void validator_validatesAckAndInboundEvent() {
        EventAckMessage ack = new EventAckMessage();
        ack.setEventId(UUID.randomUUID());
        assertTrue(validator.validateOutboundAck(ack));
        assertFalse(validator.validateOutboundAck(new EventAckMessage()));

        DeviceEventMessage evt = new DeviceEventMessage();
        evt.setEventId(UUID.randomUUID());
        evt.setEventType("DISPENSE_RESULT");
        assertTrue(validator.validateInboundEvent(evt));
        assertFalse(validator.validateInboundEvent(new DeviceEventMessage()));
    }
}
