package com.vendingmachine.product.service;

import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.machine.entity.Machine;
import com.vendingmachine.machine.entity.MachineStatus;
import com.vendingmachine.product.dto.AdminProductInventoryResponseDto;
import com.vendingmachine.product.dto.AdminProductRestockRequestDto;
import com.vendingmachine.product.dto.AdminProductUpdateRequestDto;
import com.vendingmachine.product.entity.Product;
import com.vendingmachine.product.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminProductInventoryServiceTest {

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private AdminProductInventoryService service;

    @Test
    void restockProduct_increasesStockQuantity() {
        UUID productId = UUID.randomUUID();
        Machine machine = new Machine(UUID.randomUUID(), "VM001", "FreshVend 01", MachineStatus.ACTIVE, null);
        Product product = new Product(productId, machine, "Aquafina 500ml", null, null, 8000, 1, 5, 1, true);

        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(product));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminProductInventoryResponseDto result = service.restockProduct(
                productId,
                new AdminProductRestockRequestDto(10, "Morning refill")
        );

        assertThat(result.stockQuantity()).isEqualTo(15);
        assertThat(result.reservedQuantity()).isEqualTo(1);
        assertThat(result.availableStock()).isEqualTo(14);
    }

    @Test
    void updateProduct_rejectsStockBelowReservedQuantity() {
        UUID productId = UUID.randomUUID();
        Machine machine = new Machine(UUID.randomUUID(), "VM001", "FreshVend 01", MachineStatus.ACTIVE, null);
        Product product = new Product(productId, machine, "Snack Lay's", null, null, 15000, 2, 5, 3, true);

        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> service.updateProduct(productId, new AdminProductUpdateRequestDto(null, 2, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("nhỏ hơn số lượng đang giữ chỗ");
    }

    @Test
    void updateProduct_updatesPriceAndActiveStatus() {
        UUID productId = UUID.randomUUID();
        Machine machine = new Machine(UUID.randomUUID(), "VM001", "FreshVend 01", MachineStatus.ACTIVE, null);
        Product product = new Product(productId, machine, "Doublemint", null, null, 5000, 3, 4, 0, true);

        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(product));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminProductInventoryResponseDto result = service.updateProduct(
                productId,
                new AdminProductUpdateRequestDto(6000, 6, false)
        );

        assertThat(result.priceVnd()).isEqualTo(6000);
        assertThat(result.stockQuantity()).isEqualTo(6);
        assertThat(result.active()).isFalse();
    }
}
