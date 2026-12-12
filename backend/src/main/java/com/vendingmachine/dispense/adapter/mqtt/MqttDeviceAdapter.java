package com.vendingmachine.dispense.adapter.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.common.exception.ErrorCode;
import com.vendingmachine.dispense.adapter.DeviceAdapter;
import com.vendingmachine.dispense.adapter.DeviceEventListener;
import com.vendingmachine.dispense.dto.DeviceEventMessage;
import com.vendingmachine.dispense.dto.DispenseCommandMessage;
import com.vendingmachine.dispense.dto.EventAckMessage;
import com.vendingmachine.dispense.dto.HeartbeatMessage;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Real MQTT adapter for hardware communication (ESP32) according to docs/MQTT_CONTRACT.md.
 * Active when app.mqtt.enabled=true. Marked as @Primary to override SimulatedDeviceAdapter.
 */
@Component
@ConditionalOnProperty(name = "app.mqtt.enabled", havingValue = "true")
@Primary
public class MqttDeviceAdapter implements DeviceAdapter, MqttCallbackExtended {

    private static final Logger log = LoggerFactory.getLogger(MqttDeviceAdapter.class);

    private final MqttProperties properties;
    private final ObjectMapper objectMapper;
    private final MqttPayloadValidator payloadValidator = new MqttPayloadValidator();
    private final MqttMetricsTracker metricsTracker = new MqttMetricsTracker();

    private volatile IMqttClient mqttClient;
    private volatile DeviceEventListener eventListener;

    private final Map<String, MachinePresenceState> presenceByMachine = new ConcurrentHashMap<>();

    private final AtomicBoolean isConnecting = new AtomicBoolean(false);
    private final AtomicLong reconnectAttempts = new AtomicLong(0);
    private volatile Instant lastConnectedAt;
    private ScheduledExecutorService reconnectScheduler;

    private record MachinePresenceState(Instant lastHeartbeatAt, HeartbeatMessage lastHeartbeatMessage, Instant lastActivityAt) {
        MachinePresenceState withActivity(Instant activityAt) {
            return new MachinePresenceState(lastHeartbeatAt, lastHeartbeatMessage, activityAt);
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

    @org.springframework.beans.factory.annotation.Autowired
    public MqttDeviceAdapter(MqttProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /**
     * Testing constructor allowing injection of a mock or custom IMqttClient.
     */
    public MqttDeviceAdapter(MqttProperties properties, ObjectMapper objectMapper, IMqttClient mqttClient) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.mqttClient = mqttClient;
    }

    public void setEventListener(DeviceEventListener eventListener) {
        this.eventListener = eventListener;
    }

    public void setMqttClient(IMqttClient mqttClient) {
        this.mqttClient = mqttClient;
    }

    @PostConstruct
    public void start() {
        log.info("[MQTT ADAPTER] Initializing MQTT Device Adapter for broker: {}, clientId: {}, machineId: {}",
                properties.getBrokerUrl(), properties.getClientId(), properties.getMachineId());

        if (mqttClient == null) {
            try {
                mqttClient = new MqttClient(properties.getBrokerUrl(), properties.getClientId(), new MemoryPersistence());
            } catch (MqttException e) {
                log.error("[MQTT ADAPTER] Failed to instantiate MqttClient: {}", e.getMessage(), e);
                return;
            }
        }

        try {
            mqttClient.setCallback(this);
        } catch (Exception e) {
            log.warn("[MQTT ADAPTER] Could not register callback on client: {}", e.getMessage());
        }

        reconnectScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "mqtt-reconnect-worker");
            t.setDaemon(true);
            return t;
        });

        // Trigger initial connection
        connect();

        // Schedule periodic health check / reconnect retry in case initial connection failed or dropped
        long reconnectInterval = properties.getEffectiveReconnectIntervalSeconds();
        reconnectScheduler.scheduleWithFixedDelay(
                this::checkConnectionAndReconnect, reconnectInterval, reconnectInterval, TimeUnit.SECONDS);
    }

    @PreDestroy
    public void stop() {
        log.info("[MQTT ADAPTER] Shutting down MQTT Device Adapter");
        if (reconnectScheduler != null) {
            try {
                reconnectScheduler.shutdownNow();
            } catch (Exception e) {
                log.warn("[MQTT ADAPTER] Error shutting down reconnectScheduler: {}", e.getMessage());
            }
        }

        if (mqttClient != null) {
            try {
                if (mqttClient.isConnected()) {
                    try {
                        mqttClient.disconnectForcibly(1000);
                    } catch (Exception e) {
                        log.warn("[MQTT ADAPTER] Error during MQTT client disconnect: {}", e.getMessage());
                    }
                }
                if (mqttClient instanceof MqttClient mc) {
                    mc.close(true);
                } else {
                    mqttClient.close();
                }
            } catch (Exception e) {
                log.warn("[MQTT ADAPTER] Error closing MQTT client: {}", e.getMessage());
            }
        }
    }

    public void connect() {
        if (mqttClient == null || mqttClient.isConnected() || !isConnecting.compareAndSet(false, true)) {
            return;
        }
        try {
            reconnectAttempts.incrementAndGet();
            MqttConnectOptions options = buildConnectOptions();
            log.info("[MQTT ADAPTER] Attempting connection to broker {} (cleanSession={})...",
                    properties.getBrokerUrl(), options.isCleanSession());
            mqttClient.connect(options);
            lastConnectedAt = Instant.now();
            log.info("[MQTT ADAPTER] Connected successfully to MQTT broker!");
            // Note: subscribeTopics() is invoked via MqttCallbackExtended.connectComplete(reconnect, serverURI)
            // for both initial connect and automatic reconnects, preventing duplicate subscriptions.
        } catch (MqttException e) {
            log.warn("[MQTT ADAPTER] Initial connection to broker {} failed (ReasonCode: {}): {}. Background retry is active.",
                    properties.getBrokerUrl(), e.getReasonCode(), e.getMessage());
        } catch (Exception e) {
            log.error("[MQTT ADAPTER] Unexpected error while connecting to MQTT broker: {}", e.getMessage(), e);
        } finally {
            isConnecting.set(false);
        }
    }

    private void checkConnectionAndReconnect() {
        if (mqttClient != null && !mqttClient.isConnected()) {
            log.debug("[MQTT ADAPTER] Background check: broker not connected. Retrying connection...");
            connect();
        }
    }

    private MqttConnectOptions buildConnectOptions() {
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

    synchronized void subscribeTopics() {
        if (mqttClient == null || !mqttClient.isConnected()) {
            return;
        }

        String machineId = properties.getMachineId();
        String eventsTopic = getEventsTopic(machineId);
        String heartbeatTopic = getHeartbeatTopic(machineId);

        try {
            // Subscribe to events topic (QoS 1) and heartbeat topic (QoS 0)
            mqttClient.subscribe(eventsTopic, 1);
            mqttClient.subscribe(heartbeatTopic, 0);
            log.info("[MQTT ADAPTER] Subscribed to topics: '{}' (QoS 1) and '{}' (QoS 0)", eventsTopic, heartbeatTopic);
        } catch (MqttException e) {
            log.error("[MQTT ADAPTER] Failed to subscribe to topics: {}", e.getMessage(), e);
        }
    }

    @Override
    public boolean isDeviceOnline(String machineId) {
        String targetMachineId = (machineId != null && !machineId.isBlank()) ? machineId : properties.getMachineId();

        // 1. MQTT broker must be connected
        if (mqttClient == null || !mqttClient.isConnected()) {
            log.debug("[MQTT ADAPTER] Device {} considered OFFLINE: MQTT client not connected to broker", targetMachineId);
            return false;
        }

        // 2. Strict Heartbeat / Recent Activity Verification
        if (properties.isRequireHeartbeatForOnline()) {
            MachinePresenceState state = presenceByMachine.get(targetMachineId);
            Instant cutoff = Instant.now().minusSeconds(properties.getEffectiveHeartbeatTimeoutSeconds());

            if (state == null) {
                log.debug("[MQTT ADAPTER] Device {} considered OFFLINE: No heartbeat or activity ever received", targetMachineId);
                return false;
            }

            Instant latestSignal = state.latestSignal();
            if (latestSignal == null) {
                log.debug("[MQTT ADAPTER] Device {} considered OFFLINE: No valid signal timestamp", targetMachineId);
                return false;
            }

            boolean fresh = cutoff.isBefore(latestSignal);
            if (!fresh) {
                log.warn("[MQTT ADAPTER] Device {} considered OFFLINE: Last signal was at {} (older than {}s timeout)",
                        targetMachineId, latestSignal, properties.getEffectiveHeartbeatTimeoutSeconds());
            }
            return fresh;
        }

        // Relaxed mode (e.g. dev/testing without heartbeat generator)
        return true;
    }

    @Override
    public void sendDispenseCommand(DispenseCommandMessage command) {
        if (command == null) {
            log.warn("[MQTT ADAPTER] Attempted to send null dispense command");
            return;
        }

        if (mqttClient == null || !mqttClient.isConnected()) {
            log.error("[MQTT ADAPTER] Cannot send dispense command {}: MQTT broker not connected!", command.getCommandId());
            throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR,
                    "MQTT Broker không kết nối. Không thể phát lệnh xuất hàng.", HttpStatus.SERVICE_UNAVAILABLE);
        }

        String machineId = MqttTopicResolver.sanitizeMachineId(command.getMachineId(), properties.getEffectiveMachineId());
        String topic = getCommandsTopic(machineId);
        payloadValidator.validateOutboundCommand(command);

        try {
            log.info("[MQTT ADAPTER] Publishing dispense command {} to topic '{}' (QoS 1, Slot {})",
                    command.getCommandId(), topic, command.getSlotNumber());
            publishJsonQos1(topic, command);
            metricsTracker.recordCommandPublished();
        } catch (Exception e) {
            metricsTracker.recordPublishFailure();
            log.error("[MQTT ADAPTER] Failed to publish dispense command {} to topic {}: {}",
                    command.getCommandId(), topic, e.getMessage(), e);
            throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR,
                    "Lỗi khi gửi lệnh xuất hàng qua MQTT: " + e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Override
    public void sendEventAck(EventAckMessage ack) {
        if (ack == null) {
            log.warn("[MQTT ADAPTER] Attempted to send null event ack");
            return;
        }

        if (mqttClient == null || !mqttClient.isConnected()) {
            log.warn("[MQTT ADAPTER] Cannot send event ack {}: MQTT broker not connected", ack.getAckId());
            return;
        }

        String machineId = MqttTopicResolver.sanitizeMachineId(ack.getMachineId(), properties.getEffectiveMachineId());
        String topic = getEventsAckTopic(machineId);
        payloadValidator.validateOutboundAck(ack);

        try {
            log.info("[MQTT ADAPTER] Publishing event ACK {} for eventId {} to topic '{}'",
                    ack.getAckId(), ack.getEventId(), topic);
            publishJsonQos1(topic, ack);
            metricsTracker.recordEventAckPublished();
        } catch (Exception e) {
            metricsTracker.recordPublishFailure();
            log.error("[MQTT ADAPTER] Failed to publish event ACK {} to topic {}: {}",
                    ack.getAckId(), topic, e.getMessage(), e);
        }
    }

    private void publishJsonQos1(String topic, Object payloadObject) throws Exception {
        String payload = objectMapper.writeValueAsString(payloadObject);
        MqttMessage message = new MqttMessage(payload.getBytes(StandardCharsets.UTF_8));
        message.setQos(1); // QoS 1 as mandated by MQTT Contract §11
        message.setRetained(false); // MUST NOT be retained
        mqttClient.publish(topic, message);
    }

    @Override
    public String getAdapterType() {
        return "MQTT";
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // MqttCallbackExtended Implementation
    // ─────────────────────────────────────────────────────────────────────────────

    @Override
    public void connectComplete(boolean reconnect, String serverURI) {
        lastConnectedAt = Instant.now();
        log.info("[MQTT ADAPTER] Connection complete to {} (reconnect={})", serverURI, reconnect);
        subscribeTopics();
    }

    @Override
    public void connectionLost(Throwable cause) {
        if (cause == null) {
            log.warn("[MQTT ADAPTER] MQTT connection lost: Cause is null (server closed connection or unknown reason)");
        } else if (cause instanceof MqttException me) {
            log.warn("[MQTT ADAPTER] MQTT connection lost: ReasonCode={}, Message={}", me.getReasonCode(), me.getMessage());
        } else {
            log.warn("[MQTT ADAPTER] MQTT connection lost: Type={}, Message={}", cause.getClass().getSimpleName(), cause.getMessage());
        }
    }

    @Override
    public void messageArrived(String topic, MqttMessage message) {
        if (topic == null || message == null || message.getPayload() == null) {
            log.warn("[MQTT ADAPTER] Ignoring inbound MQTT message with null topic or payload");
            return;
        }
        String payload = new String(message.getPayload(), StandardCharsets.UTF_8);
        log.info("[MQTT ADAPTER] Message arrived on topic '{}': {}", topic, payload);

        try {
            if (topic.endsWith("/events")) {
                handleDeviceEventPayload(payload);
            } else if (topic.endsWith("/heartbeat")) {
                handleHeartbeatPayload(payload);
            } else {
                log.warn("[MQTT ADAPTER] Received message on unhandled topic '{}'", topic);
            }
        } catch (Exception e) {
            log.error("[MQTT ADAPTER] Error processing message on topic '{}': {}", topic, e.getMessage(), e);
        }
    }

    @Override
    public void deliveryComplete(IMqttDeliveryToken token) {
        log.debug("[MQTT ADAPTER] Message delivery completed (messageId={})", token.getMessageId());
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // Message Dispatching & State Tracking
    // ─────────────────────────────────────────────────────────────────────────────

    private void handleDeviceEventPayload(String payload) {
        try {
            DeviceEventMessage event = objectMapper.readValue(payload, DeviceEventMessage.class);
            metricsTracker.recordEventReceived();
            if (event.getMachineId() != null) {
                Instant now = Instant.now();
                presenceByMachine.compute(event.getMachineId(), (key, existing) ->
                        existing == null ? new MachinePresenceState(null, null, now) : existing.withActivity(now));
            }

            log.info("[MQTT ADAPTER] Inbound Device Event: type={}, eventId={}, commandId={}, result={}",
                    event.getEventType(), event.getEventId(), event.getCommandId(), event.getResult());

            if (eventListener != null) {
                eventListener.onDeviceEvent(event);
            } else {
                log.warn("[MQTT ADAPTER] No DeviceEventListener registered! Dropping device event {}", event.getEventId());
            }
        } catch (Exception e) {
            metricsTracker.recordMalformedPayload();
            log.error("[MQTT ADAPTER] Failed to deserialize DeviceEventMessage: {}", e.getMessage(), e);
        }
    }

    private void handleHeartbeatPayload(String payload) {
        try {
            HeartbeatMessage heartbeat = objectMapper.readValue(payload, HeartbeatMessage.class);
            recordHeartbeat(heartbeat);
        } catch (Exception e) {
            metricsTracker.recordMalformedPayload();
            log.error("[MQTT ADAPTER] Failed to deserialize HeartbeatMessage: {}", e.getMessage(), e);
        }
    }

    public void recordHeartbeat(HeartbeatMessage heartbeat) {
        if (heartbeat == null || heartbeat.getMachineId() == null) {
            return;
        }
        metricsTracker.recordHeartbeatReceived();
        String machineId = heartbeat.getMachineId();
        Instant now = Instant.now();
        presenceByMachine.put(machineId, new MachinePresenceState(now, heartbeat, now));

        log.info("[MQTT HEARTBEAT] Machine '{}' online: FW={}, uptime={}s, RSSI={}dBm, reconnects={}",
                machineId, heartbeat.getFirmwareVersion(), heartbeat.getUptimeSeconds(),
                heartbeat.getWifiRssi(), heartbeat.getMqttReconnectCount());
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // Topic Helpers (docs/MQTT_CONTRACT.md §3)
    // ─────────────────────────────────────────────────────────────────────────────

    public String getCommandsTopic(String machineId) {
        return MqttTopicResolver.commandsTopic(machineId);
    }

    public String getEventsTopic(String machineId) {
        return MqttTopicResolver.eventsTopic(machineId);
    }

    public String getEventsAckTopic(String machineId) {
        return MqttTopicResolver.eventsAckTopic(machineId);
    }

    public String getHeartbeatTopic(String machineId) {
        return MqttTopicResolver.heartbeatTopic(machineId);
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // Getters for Inspection & Testing
    // ─────────────────────────────────────────────────────────────────────────────

    public boolean isConnected() {
        return mqttClient != null && mqttClient.isConnected();
    }

    public HeartbeatMessage getLastHeartbeatMessage(String machineId) {
        MachinePresenceState state = presenceByMachine.get(machineId);
        return state != null ? state.lastHeartbeatMessage() : null;
    }

    public Instant getLastHeartbeatTime(String machineId) {
        MachinePresenceState state = presenceByMachine.get(machineId);
        return state != null ? state.lastHeartbeatAt() : null;
    }

    public Instant getLastConnectedAt() {
        return lastConnectedAt;
    }

    public long getReconnectAttempts() {
        return reconnectAttempts.get();
    }

    public MqttProperties getProperties() {
        return properties;
    }

    public MqttMetricsTracker.Snapshot getMetricsSnapshot() {
        return metricsTracker.snapshot();
    }
}
