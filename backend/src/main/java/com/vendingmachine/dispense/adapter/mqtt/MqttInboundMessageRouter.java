package com.vendingmachine.dispense.adapter.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendingmachine.dispense.adapter.DeviceEventListener;
import com.vendingmachine.dispense.dto.DeviceEventMessage;
import com.vendingmachine.dispense.dto.HeartbeatMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Routes inbound MQTT payloads by topic suffix (/events vs /heartbeat),
 * deserializes JSON with error isolation, and forwards valid events to DeviceEventListener.
 */
public class MqttInboundMessageRouter {

    private static final Logger log = LoggerFactory.getLogger(MqttInboundMessageRouter.class);

    private final ObjectMapper objectMapper;
    private final MqttPayloadValidator payloadValidator;
    private final MqttMetricsTracker metricsTracker;
    private final Consumer<String> activityRecorder;
    private final Consumer<HeartbeatMessage> heartbeatRecorder;
    private final Supplier<DeviceEventListener> eventListenerSupplier;

    public MqttInboundMessageRouter(
            ObjectMapper objectMapper,
            MqttPayloadValidator payloadValidator,
            MqttMetricsTracker metricsTracker,
            Consumer<String> activityRecorder,
            Consumer<HeartbeatMessage> heartbeatRecorder,
            Supplier<DeviceEventListener> eventListenerSupplier) {
        this.objectMapper = objectMapper;
        this.payloadValidator = payloadValidator;
        this.metricsTracker = metricsTracker;
        this.activityRecorder = activityRecorder;
        this.heartbeatRecorder = heartbeatRecorder;
        this.eventListenerSupplier = eventListenerSupplier;
    }

    public void route(String topic, String payload) {
        if (topic == null || payload == null) {
            log.warn("[MQTT ROUTER] Ignoring inbound message with null topic or payload");
            return;
        }

        try {
            if (topic.endsWith("/events")) {
                handleDeviceEvent(payload);
            } else if (topic.endsWith("/heartbeat")) {
                handleHeartbeat(payload);
            } else {
                log.warn("[MQTT ROUTER] Received message on unhandled topic '{}'", topic);
            }
        } catch (Exception e) {
            log.error("[MQTT ROUTER] Unexpected error routing message on topic '{}': {}", topic, e.getMessage(), e);
        }
    }

    private void handleDeviceEvent(String payload) {
        try {
            DeviceEventMessage event = objectMapper.readValue(payload, DeviceEventMessage.class);
            metricsTracker.recordEventReceived();
            payloadValidator.validateInboundEvent(event);

            if (event.getMachineId() != null) {
                activityRecorder.accept(event.getMachineId());
            }

            log.info("[MQTT ROUTER] Inbound Device Event: type={}, eventId={}, commandId={}, result={}",
                    event.getEventType(), event.getEventId(), event.getCommandId(), event.getResult());

            DeviceEventListener listener = eventListenerSupplier.get();
            if (listener != null) {
                listener.onDeviceEvent(event);
            } else {
                log.warn("[MQTT ROUTER] No DeviceEventListener registered! Dropping device event {}", event.getEventId());
            }
        } catch (Exception e) {
            metricsTracker.recordMalformedPayload();
            log.error("[MQTT ROUTER] Failed to deserialize DeviceEventMessage: {}", e.getMessage(), e);
        }
    }

    private void handleHeartbeat(String payload) {
        try {
            HeartbeatMessage heartbeat = objectMapper.readValue(payload, HeartbeatMessage.class);
            heartbeatRecorder.accept(heartbeat);
        } catch (Exception e) {
            metricsTracker.recordMalformedPayload();
            log.error("[MQTT ROUTER] Failed to deserialize HeartbeatMessage: {}", e.getMessage(), e);
        }
    }
}
