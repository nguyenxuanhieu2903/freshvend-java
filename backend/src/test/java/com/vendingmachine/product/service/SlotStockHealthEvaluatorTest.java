package com.vendingmachine.product.service;

import com.vendingmachine.machine.entity.Machine;
import com.vendingmachine.machine.entity.MachineStatus;
import com.vendingmachine.product.dto.MachineSlotHealthSummaryDto;
import com.vendingmachine.product.dto.SlotStockLevel;
import com.vendingmachine.product.entity.Product;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SlotStockHealthEvaluatorTest {

    private final SlotStockHealthEvaluator evaluator = new SlotStockHealthEvaluator();

    @Test
    void evaluateLevel_classifiesOutOfStockLowStockAndHealthy() {
        assertThat(evaluator.evaluateLevel(0, 2)).isEqualTo(SlotStockLevel.OUT_OF_STOCK);
        assertThat(evaluator.evaluateLevel(1, 2)).isEqualTo(SlotStockLevel.LOW_STOCK);
        assertThat(evaluator.evaluateLevel(2, 2)).isEqualTo(SlotStockLevel.LOW_STOCK);
        assertThat(evaluator.evaluateLevel(3, 2)).isEqualTo(SlotStockLevel.HEALTHY);
    }

    @Test
    void summarizeMachine_computesCountsAndRestockListSortedBySlot() {
        Machine machine = new Machine(UUID.randomUUID(), "VM001", "FreshVend 01", MachineStatus.ACTIVE, null);
        Product slot3 = new Product(UUID.randomUUID(), machine, "Doublemint", null, null, 5000, 3, 1, 1, true);
        Product slot1 = new Product(UUID.randomUUID(), machine, "Aquafina", null, null, 8000, 1, 6, 1, true);
        Product slot2 = new Product(UUID.randomUUID(), machine, "Snack Lay's", null, null, 15000, 2, 3, 1, true);

        MachineSlotHealthSummaryDto summary = evaluator.summarizeMachine("VM001", List.of(slot3, slot1, slot2), 2);

        assertThat(summary.totalSlots()).isEqualTo(3);
        assertThat(summary.healthyCount()).isEqualTo(1);
        assertThat(summary.lowStockCount()).isEqualTo(1);
        assertThat(summary.outOfStockCount()).isEqualTo(1);
        assertThat(summary.slotsNeedingRestock()).hasSize(2);
        assertThat(summary.slotsNeedingRestock().get(0).slotNumber()).isEqualTo(2);
        assertThat(summary.slotsNeedingRestock().get(0).stockLevel()).isEqualTo(SlotStockLevel.LOW_STOCK);
        assertThat(summary.slotsNeedingRestock().get(1).slotNumber()).isEqualTo(3);
        assertThat(summary.slotsNeedingRestock().get(1).stockLevel()).isEqualTo(SlotStockLevel.OUT_OF_STOCK);
    }
}
