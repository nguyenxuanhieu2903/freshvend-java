package com.vendingmachine.dispense.adapter.mqtt;

import com.vendingmachine.dispense.dto.HeartbeatMessage;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class MqttMachinePresenceRegistryTest {

    @Test
    void isOnline_usesLatestSignalBetweenHeartbeatAndActivity() {
        MqttMachinePresenceRegistry registry = new MqttMachinePresenceRegistry();
        Instant t0 = Instant.parse("2026-12-12T08:00:00Z");

        HeartbeatMessage hb = new HeartbeatMessage();
        hb.setMachineId("VM001");
        hb.setFirmwareVersion("2.0.0");
        registry.recordHeartbeat(hb, t0);

        // Heartbeat is now 150s old (>120s), but an event arrived 10s ago
        registry.recordActivity("VM001", t0.plusSeconds(140));

        assertTrue(registry.isOnline("VM001", 120, t0.plusSeconds(150)));
        assertFalse(registry.isOnline("VM001", 120, t0.plusSeconds(270)));
    }

    @Test
    void getSnapshot_returnsFullPresenceMetadata() {
        MqttMachinePresenceRegistry registry = new MqttMachinePresenceRegistry();
        Instant now = Instant.now();
        HeartbeatMessage hb = new HeartbeatMessage();
        hb.setMachineId("VM001");
        hb.setWifiRssi(-58);
        registry.recordHeartbeat(hb, now);

        MqttMachinePresenceRegistry.PresenceSnapshot snap = registry.getSnapshot("VM001");
        assertNotNull(snap);
        assertEquals("VM001", snap.machineId());
        assertEquals(now, snap.lastHeartbeatAt());
        assertEquals(-58, snap.lastHeartbeatMessage().getWifiRssi());
    }

    @Test
    void evictStaleEntries_removesExpiredMachinesAndKeepsFreshOnes() {
        MqttMachinePresenceRegistry registry = new MqttMachinePresenceRegistry();
        Instant base = Instant.parse("2026-12-12T08:00:00Z");

        registry.recordActivity("VM_OLD", base);
        registry.recordActivity("VM_NEW", base.plusSeconds(500));

        int evicted = registry.evictStaleEntries(300, base.plusSeconds(600));

        assertEquals(1, evicted);
        assertEquals(1, registry.trackedMachineCount());
        assertNull(registry.getSnapshot("VM_OLD"));
        assertNotNull(registry.getSnapshot("VM_NEW"));
    }
}
