package com.vendingmachine.dispense.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.common.exception.ErrorCode;
import com.vendingmachine.common.exception.ResourceNotFoundException;
import com.vendingmachine.device.entity.DeviceEvent;
import com.vendingmachine.device.repository.DeviceEventRepository;
import com.vendingmachine.dispense.adapter.DeviceAdapter;
import com.vendingmachine.dispense.adapter.mqtt.MqttDeviceAdapter;
import com.vendingmachine.dispense.adapter.simulated.SimulatedDeviceAdapter;
import com.vendingmachine.dispense.dto.*;
import com.vendingmachine.dispense.entity.DispenseCommand;
import com.vendingmachine.dispense.entity.DispenseCommandStatus;
import com.vendingmachine.dispense.repository.DispenseCommandRepository;
import com.vendingmachine.machine.entity.Machine;
import com.vendingmachine.machine.repository.MachineRepository;
import com.vendingmachine.order.entity.Order;
import com.vendingmachine.order.entity.OrderStatus;
import com.vendingmachine.order.repository.OrderRepository;
import com.vendingmachine.product.entity.Product;
import com.vendingmachine.product.service.InventoryReservationService;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.*;

@Service
public class DispenseServiceImpl implements DispenseService {

    private static final Logger log = LoggerFactory.getLogger(DispenseServiceImpl.class);
    private static final String EVENT_COMMAND_ACCEPTED = "COMMAND_ACCEPTED";
    private static final String EVENT_COMMAND_REJECTED = "COMMAND_REJECTED";
    private static final String EVENT_DISPENSE_RESULT = "DISPENSE_RESULT";
    private static final String RESULT_SUCCESS = "SUCCESS";
    private static final String RESULT_FAILURE = "FAILURE";
    private static final String RESULT_UNCERTAIN = "UNCERTAIN";

    private final OrderRepository orderRepository;
    private final InventoryReservationService inventoryReservationService;
    private final MachineRepository machineRepository;
    private final DispenseCommandRepository dispenseCommandRepository;
    private final DeviceEventRepository deviceEventRepository;
    private final DeviceAdapter deviceAdapter;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private ObjectProvider<DispenseService> dispenseServiceProvider;

    @Value("${app.dispense.command-timeout-seconds:45}")
    private int commandTimeoutSeconds;

    @Value("${app.dispense.motor-run-ms:800}")
    private int motorRunMs;

    public DispenseServiceImpl(OrderRepository orderRepository,
                               InventoryReservationService inventoryReservationService,
                               MachineRepository machineRepository,
                               DispenseCommandRepository dispenseCommandRepository,
                               DeviceEventRepository deviceEventRepository,
                               DeviceAdapter deviceAdapter,
                               ObjectMapper objectMapper) {
        this.orderRepository = orderRepository;
        this.inventoryReservationService = inventoryReservationService;
        this.machineRepository = machineRepository;
        this.dispenseCommandRepository = dispenseCommandRepository;
        this.deviceEventRepository = deviceEventRepository;
        this.deviceAdapter = deviceAdapter;
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public void init() {
        if (deviceAdapter instanceof SimulatedDeviceAdapter simulated) {
            simulated.setEventListener(event -> {
                if (dispenseServiceProvider != null) {
                    dispenseServiceProvider.getObject().handleDeviceEvent(event);
                } else {
                    handleDeviceEvent(event);
                }
            });
            log.info("Registered DispenseService proxy listener to SimulatedDeviceAdapter");
        } else if (deviceAdapter instanceof MqttDeviceAdapter mqtt) {
            mqtt.setEventListener(event -> {
                if (dispenseServiceProvider != null) {
                    dispenseServiceProvider.getObject().handleDeviceEvent(event);
                } else {
                    handleDeviceEvent(event);
                }
            });
            log.info("Registered DispenseService proxy listener to MqttDeviceAdapter");
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public DispenseTriggerResponseDto triggerDispensing(UUID orderId) {
        if (orderId == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "OrderId cannot be null", HttpStatus.BAD_REQUEST);
        }

        // Lock order for update to ensure safe state transition
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.ORDER_NOT_FOUND, "Không tìm thấy đơn hàng."));

        // Rule 1: Only eligible PAID orders may start dispensing
        if (order.getStatus() != OrderStatus.PAID) {
            if (order.getStatus() == OrderStatus.DISPENSING) {
                UUID cmdId = dispenseCommandRepository.findFirstByOrderIdOrderByCreatedAtDesc(orderId)
                        .map(DispenseCommand::getCommandId)
                        .orElse(null);
                return new DispenseTriggerResponseDto(orderId, cmdId, OrderStatus.DISPENSING.name(), "Đơn hàng đang trong quá trình xuất hàng.");
            }
            if (order.getStatus() == OrderStatus.COMPLETED) {
                return new DispenseTriggerResponseDto(orderId, null, OrderStatus.COMPLETED.name(), "Đơn hàng đã hoàn tất xuất hàng.");
            }
            throw new BusinessException(ErrorCode.ORDER_NOT_PAID,
                    "Chỉ đơn hàng đã thanh toán mới được phép xuất hàng. Trạng thái hiện tại: " + order.getStatus(),
                    HttpStatus.CONFLICT);
        }

        // Check if there is already an active command for this order
        List<DispenseCommand> existingCommands = dispenseCommandRepository.findByOrderIdOrderByCreatedAtDesc(orderId);
        for (DispenseCommand existing : existingCommands) {
            if (DispenseCommandStatus.isActiveStatus(existing.getStatus())) {
                log.info("Order {} already has active dispense command {}", orderId, existing.getCommandId());
                return new DispenseTriggerResponseDto(orderId, existing.getCommandId(), OrderStatus.DISPENSING.name(), "Đã có lệnh xuất hàng đang xử lý.");
            }
        }

        Machine machine = order.getMachine();
        Product product = order.getProduct();
        if (machine == null || product == null) {
            throw new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR, "Dữ liệu đơn hàng thiếu thông tin máy hoặc sản phẩm.", HttpStatus.INTERNAL_SERVER_ERROR);
        }

        Integer slotNumber = product.getSlotNumber();
        String machineCode = machine.getMachineCode();
        Instant now = Instant.now();
        UUID commandId = UUID.randomUUID();
        boolean isOnline = deviceAdapter.isDeviceOnline(machineCode);

        order.setDispensingStartedAt(now);
        order.setUpdatedAt(now);

        DispenseCommand command = new DispenseCommand();
        command.setCommandId(commandId);
        command.setOrder(order);
        command.setMachine(machine);
        command.setSlotNumber(slotNumber);
        command.setAttemptCount(1);
        command.setCreatedAt(now);

        if (!isOnline) {
            log.warn("Device {} is OFFLINE. Cannot publish command {}. Transitioning order to NEEDS_RECONCILIATION",
                    machineCode, commandId);
            command.setStatus(DispenseCommandStatus.FAILED.name());
            command.setFailureCode(ErrorCode.DEVICE_OFFLINE);
            command.setFailureMessage("Device is offline. Safe hold for manual reconciliation.");
            command.setFinishedAt(now);
            dispenseCommandRepository.save(command);

            order.setStatus(OrderStatus.NEEDS_RECONCILIATION);
            orderRepository.save(order);

            return new DispenseTriggerResponseDto(orderId, commandId, OrderStatus.NEEDS_RECONCILIATION.name(),
                    "Thiết bị đang ngoại tuyến. Đơn hàng chuyển sang trạng thái đối soát an toàn.");
        }

        // Persist DISPENSING order and PUBLISHED command once prior to dispatching via adapter
        order.setStatus(OrderStatus.DISPENSING);
        orderRepository.save(order);

        command.setStatus(DispenseCommandStatus.PUBLISHED.name());
        command.setPublishedAt(now);
        dispenseCommandRepository.save(command);

        log.info("Created DispenseCommand {} for order {}, machine {}, slot {}",
                commandId, orderId, machineCode, slotNumber);

        DispenseCommandMessage message = new DispenseCommandMessage(
                commandId,
                machineCode,
                orderId,
                slotNumber,
                now,
                now.plusSeconds(commandTimeoutSeconds),
                Map.of("motorRunMs", motorRunMs)
        );
        deviceAdapter.sendDispenseCommand(message);

        return new DispenseTriggerResponseDto(orderId, commandId, OrderStatus.DISPENSING.name(), "Lệnh xuất hàng đã được phát tới máy.");
    }

    @Override
    @Transactional
    public void handleDeviceEvent(DeviceEventMessage event) {
        if (event == null || event.getEventId() == null || event.getCommandId() == null) {
            log.warn("Received invalid or null device event");
            return;
        }

        UUID eventId = event.getEventId();
        UUID commandId = event.getCommandId();
        String eventType = event.getEventType();

        log.info("Received device event: type={}, eventId={}, commandId={}, machineId={}",
                eventType, eventId, commandId, event.getMachineId());

        // Fast-path / Idempotency check: Has this eventId already been processed and committed?
        if (deviceEventRepository.existsByEventId(eventId)) {
            log.info("Duplicate eventId {} detected in device_events; returning idempotent ACK", eventId);
            // Re-send ACK in case device missed the previous ACK (Crash after commit or network loss)
            sendAckAfterCommit(event);
            return;
        }

        // 1. Fetch associated DispenseCommand FIRST (Verify command exists before DB persist to prevent FK constraint violation)
        DispenseCommand command = dispenseCommandRepository.findByCommandId(commandId).orElse(null);
        if (command == null) {
            log.warn("Device event {} refers to non-existent commandId {}. Skipping state transition and DB persist to avoid FK violation.",
                    eventId, commandId);
            sendAckAfterCommit(event);
            return;
        }

        // 2. Persist DeviceEvent into database for durable audit trail (Safe because command exists)
        DeviceEvent deviceEvent = new DeviceEvent();
        deviceEvent.setEventId(eventId);
        deviceEvent.setCommandId(command.getCommandId());
        deviceEvent.setEventType(eventType);
        deviceEvent.setSlotNumber(event.getSlotNumber());

        if (event.getMachineId() != null) {
            machineRepository.findByMachineCode(event.getMachineId()).ifPresent(deviceEvent::setMachine);
        }

        try {
            deviceEvent.setPayload(objectMapper.writeValueAsString(event));
        } catch (Exception e) {
            deviceEvent.setPayload(event.toString());
        }
        deviceEvent.setCreatedAt(Instant.now());
        deviceEventRepository.save(deviceEvent);

        Order order = command.getOrder();
        if (order == null) {
            log.warn("DispenseCommand {} has no associated order", commandId);
            sendAckAfterCommit(event);
            return;
        }

        // 3. Process event type
        String normalizedType = eventType != null ? eventType.toUpperCase(Locale.ROOT) : "";
        switch (normalizedType) {
            case EVENT_COMMAND_ACCEPTED -> handleCommandAccepted(command, event);
            case EVENT_COMMAND_REJECTED -> handleCommandRejected(command, order, event);
            case EVENT_DISPENSE_RESULT -> handleDispenseResult(command, order, event);
            default -> log.warn("Unknown event type: {}", eventType);
        }

        // 4. Commit-First Policy: Publish EVENT_ACK strictly AFTER database transaction commits
        sendAckAfterCommit(event);
    }

    private void handleCommandAccepted(DispenseCommand command, DeviceEventMessage event) {
        if (DispenseCommandStatus.PENDING.name().equals(command.getStatus())
                || DispenseCommandStatus.PUBLISHED.name().equals(command.getStatus())) {
            command.setStatus(DispenseCommandStatus.ACKNOWLEDGED.name());
            command.setAcknowledgedAt(event.getTimestamp() != null ? event.getTimestamp() : Instant.now());
            dispenseCommandRepository.save(command);
            log.info("Dispense command {} marked as ACKNOWLEDGED", command.getCommandId());
        }
    }

    private void handleCommandRejected(DispenseCommand command, Order order, DeviceEventMessage event) {
        String reason = event.getRejectionReason() != null ? event.getRejectionReason() : "UNKNOWN_REJECTION";
        log.warn("Dispense command {} REJECTED by device: {}", command.getCommandId(), reason);

        command.setStatus(DispenseCommandStatus.REJECTED.name());
        command.setFailureCode(reason);
        command.setFinishedAt(Instant.now());
        dispenseCommandRepository.save(command);

        // If rejection is DUPLICATE_COMMAND and order is already COMPLETED, do not mutate order
        if ("DUPLICATE_COMMAND".equalsIgnoreCase(reason) && order.getStatus() == OrderStatus.COMPLETED) {
            log.info("Duplicate command rejection for already COMPLETED order {}. No state mutation.", order.getId());
            return;
        }

        // Reject prior to motor execution -> Safe to release reservation, do not deduct stock
        if (order.getStatus() == OrderStatus.DISPENSING || order.getStatus() == OrderStatus.PAID) {
            order.setStatus(OrderStatus.DISPENSE_FAILED);
            order.setUpdatedAt(Instant.now());
            orderRepository.save(order);

            releaseReservationWithoutStockDeduction(order);
        }
    }

    private void handleDispenseResult(DispenseCommand command, Order order, DeviceEventMessage event) {
        String result = event.getResult() != null ? event.getResult().toUpperCase(Locale.ROOT) : "";
        Instant now = Instant.now();

        switch (result) {
            case RESULT_SUCCESS -> {
                if (order.getStatus() == OrderStatus.COMPLETED) {
                    log.info("Order {} is already COMPLETED; skipping duplicate stock deduction", order.getId());
                    return;
                }

                command.setStatus(DispenseCommandStatus.COMPLETED.name());
                command.setFinishedAt(now);
                dispenseCommandRepository.save(command);

                deductStockAndReleaseReservation(order);

                order.setStatus(OrderStatus.COMPLETED);
                order.setCompletedAt(now);
                order.setUpdatedAt(now);
                orderRepository.save(order);

                log.info("Order {} COMPLETED. Physical stock deducted and reservation cleared. Verification: {}",
                        order.getId(), event.getVerificationLevel());
            }
            case RESULT_FAILURE -> {
                if (order.getStatus() == OrderStatus.DISPENSE_FAILED) {
                    log.info("Order {} is already DISPENSE_FAILED; skipping duplicate failure processing", order.getId());
                    return;
                }

                command.setStatus(DispenseCommandStatus.FAILED.name());
                command.setFailureCode(event.getFailureCode());
                command.setFailureMessage(event.getFailureMessage());
                command.setFinishedAt(now);
                dispenseCommandRepository.save(command);

                releaseReservationWithoutStockDeduction(order);

                order.setStatus(OrderStatus.DISPENSE_FAILED);
                order.setUpdatedAt(now);
                orderRepository.save(order);

                log.warn("Order {} marked as DISPENSE_FAILED. FailureCode: {}, Reason: {}. Reservation released.",
                        order.getId(), event.getFailureCode(), event.getFailureMessage());
            }
            case RESULT_UNCERTAIN -> {
                order.setStatus(OrderStatus.NEEDS_RECONCILIATION);
                order.setUpdatedAt(now);
                orderRepository.save(order);

                command.setStatus(DispenseCommandStatus.UNCERTAIN.name());
                command.setFailureCode(event.getFailureCode());
                command.setFailureMessage(event.getFailureMessage());
                command.setFinishedAt(now);
                dispenseCommandRepository.save(command);

                log.warn("Order {} marked as NEEDS_RECONCILIATION. Stock and reservation preserved for manual audit.",
                        order.getId());
            }
            default -> log.warn("Unknown dispense result '{}' for command {}", event.getResult(), command.getCommandId());
        }
    }

    private void deductStockAndReleaseReservation(Order order) {
        inventoryReservationService.deductStockAndReleaseReservation(order);
    }

    private void releaseReservationWithoutStockDeduction(Order order) {
        boolean released = inventoryReservationService.releaseReservation(order, false, true);
        if (released) {
            log.info("Released reservation for order {} without stock deduction", order.getId());
        } else if (!order.isReservationHeld()) {
            log.info("Order {} does not hold an active reservation; skipping release", order.getId());
        }
    }

    private void sendAckAfterCommit(DeviceEventMessage event) {
        EventAckMessage ack = new EventAckMessage(
                UUID.randomUUID(),
                event.getEventId(),
                event.getCommandId(),
                event.getMachineId(),
                event.getOrderId(),
                "PROCESSED",
                Instant.now()
        );

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deviceAdapter.sendEventAck(ack);
                }
            });
        } else {
            deviceAdapter.sendEventAck(ack);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public DispenseCommandResponseDto getDispenseCommandByOrderId(UUID orderId) {
        DispenseCommand cmd = dispenseCommandRepository.findFirstByOrderIdOrderByCreatedAtDesc(orderId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ErrorCode.DISPENSE_COMMAND_NOT_FOUND, "Không tìm thấy lệnh xuất hàng cho đơn này."));
        return toCommandResponseDto(orderId, cmd);
    }

    @Override
    @Scheduled(fixedDelayString = "${app.dispense.timeout-check-interval-ms:5000}")
    @Transactional
    public int checkAndHandleTimeouts() {
        Instant cutoff = Instant.now().minusSeconds(commandTimeoutSeconds);
        List<DispenseCommand> timedOutCommands = dispenseCommandRepository.findTimedOutCommands(
                DispenseCommandStatus.ACTIVE_STATUS_NAMES, cutoff);

        if (timedOutCommands.isEmpty()) {
            return 0;
        }

        int count = 0;
        Instant now = Instant.now();
        for (DispenseCommand cmd : timedOutCommands) {
            log.warn("DispenseCommand {} timed out after {} seconds. Transitioning to TIMEOUT / NEEDS_RECONCILIATION",
                    cmd.getCommandId(), commandTimeoutSeconds);

            cmd.setStatus(DispenseCommandStatus.TIMEOUT.name());
            cmd.setFailureCode(DispenseCommandStatus.TIMEOUT.name());
            cmd.setFailureMessage("No response from device within timeout limit of " + commandTimeoutSeconds + "s.");
            cmd.setFinishedAt(now);
            dispenseCommandRepository.save(cmd);

            Order order = cmd.getOrder();
            if (order != null && order.getStatus() == OrderStatus.DISPENSING) {
                // Rule: Timeout is NOT proof of failure. Transition to NEEDS_RECONCILIATION.
                order.setStatus(OrderStatus.NEEDS_RECONCILIATION);
                order.setUpdatedAt(now);
                orderRepository.save(order);
            }
            count++;
        }

        if (count > 0) {
            log.info("Handled {} timed-out dispense commands", count);
        }
        return count;
    }

    private DispenseCommandResponseDto toCommandResponseDto(UUID orderId, DispenseCommand cmd) {
        DispenseCommandResponseDto dto = new DispenseCommandResponseDto();
        dto.setCommandId(cmd.getCommandId());
        dto.setOrderId(orderId);
        dto.setMachineCode(cmd.getMachine() != null ? cmd.getMachine().getMachineCode() : null);
        dto.setSlotNumber(cmd.getSlotNumber());
        dto.setStatus(cmd.getStatus());
        dto.setAttemptCount(cmd.getAttemptCount());
        dto.setFailureCode(cmd.getFailureCode());
        dto.setFailureMessage(cmd.getFailureMessage());
        dto.setPublishedAt(cmd.getPublishedAt());
        dto.setAcknowledgedAt(cmd.getAcknowledgedAt());
        dto.setFinishedAt(cmd.getFinishedAt());
        dto.setCreatedAt(cmd.getCreatedAt());
        return dto;
    }
}
