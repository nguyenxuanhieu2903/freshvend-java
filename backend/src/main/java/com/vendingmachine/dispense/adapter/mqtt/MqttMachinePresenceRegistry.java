package com.vendingmachine.dispense.adapter.mqtt;

import com.vendingmachine.dispense.dto.HeartbeatMessage;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe registry tracking ESP32 machine heartbeat and activity presence states,
 * supporting timeout evaluation and stale entry eviction.
 */
public class MqttMachinePresenceRegistry {

    public record PresenceSnapshot(
            String machineId,
            Instant lastHeartbeatAt,
            HeartbeatMessage lastHeartbeatMessage,
            Instant lastActivityAt,
            Instant latestSignalAt
    ) {
    }

    private record Entry(Instant lastHeartbeatAt, HeartbeatMessage lastHeartbeatMessage, Instant lastActivityAt) {
        Entry withActivity(Instant activityAt) {
            return new Entry(lastHeartbeatAt, lastHeartbeatMessage, activityAt);
        }

        Instant latestSignal() {
            if (lastHeartbeatAt == null) {
                return lastActivityAt;
            }
            if (lastActivityAt == null) {
                return lastHeartbeatAt;
            }
            return lastActivityAt.isAfter(lastHeartbeatAt) ? lastActivityAt : lastHeartbeatAt;
        }
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    public void recordHeartbeat(HeartbeatMessage heartbeat, Instant timestamp) {
        if (heartbeat == null || heartbeat.getMachineId() == null || heartbeat.getMachineId().isBlank()) {
            return;
        }
        Instant now = timestamp != null ? timestamp : Instant.now();
        entries.put(heartbeat.getMachineId().trim(), new Entry(now, heartbeat, now));
    }

    public void recordActivity(String machineId, Instant timestamp) {
        if (machineId == null || machineId.isBlank()) {
            return;
        }
        Instant now = timestamp != null ? timestamp : Instant.now();
        entries.compute(machineId.trim(), (key, existing) ->
                existing == null ? new Entry(null, null, now) : existing.withActivity(now));
    }

    public boolean isOnline(String machineId, long timeoutSeconds, Instant now) {
        if (machineId == null || machineId.isBlank()) {
            return false;
        }
        Entry entry = entries.get(machineId.trim());
        if (entry == null) {
            return false;
        }
        Instant latest = entry.latestSignal();
        if (latest == null) {
            return false;
        }
        Instant cutoff = (now != null ? now : Instant.now()).minusSeconds(Math.max(1L, timeoutSeconds));
        return cutoff.isBefore(latest);
    }

    public HeartbeatMessage getLastHeartbeatMessage(String machineId) {
        if (machineId == null) {
            return null;
        }
        Entry entry = entries.get(machineId.trim());
        return entry != null ? entry.lastHeartbeatMessage() : null;
    }

    public Instant getLastHeartbeatTime(String machineId) {
        if (machineId == null) {
            return null;
        }
        Entry entry = entries.get(machineId.trim());
        return entry != null ? entry.lastHeartbeatAt() : null;
    }

    public PresenceSnapshot getSnapshot(String machineId) {
        if (machineId == null || machineId.isBlank()) {
            return null;
        }
        String key = machineId.trim();
        Entry entry = entries.get(key);
        if (entry == null) {
            return null;
        }
        return new PresenceSnapshot(key, entry.lastHeartbeatAt(), entry.lastHeartbeatMessage(),
                entry.lastActivityAt(), entry.latestSignal());
    }

    public int evictStaleEntries(long maxAgeSeconds, Instant now) {
        Instant cutoff = (now != null ? now : Instant.now()).minusSeconds(Math.max(1L, maxAgeSeconds));
        int removed = 0;
        for (Map.Entry<String, Entry> e : entries.entrySet()) {
            Instant latest = e.getValue().latestSignal();
            if (latest == null || latest.isBefore(cutoff)) {
                if (entries.remove(e.getKey(), e.getValue())) {
                    removed++;
                }
            }
        }
        return removed;
    }

    public int trackedMachineCount() {
        return entries.size();
    }
}
