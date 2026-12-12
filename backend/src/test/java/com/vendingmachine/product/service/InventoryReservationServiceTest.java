package com.vendingmachine.product.service;

import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.common.exception.ErrorCode;
import com.vendingmachine.order.entity.Order;
import com.vendingmachine.product.entity.Product;
import com.vendingmachine.product.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryReservationServiceTest {

    @Mock
    private ProductRepository productRepository;

    @InjectMocks
    private InventoryReservationService inventoryReservationService;

    private UUID productId;
    private Product product;
    private Order order;

    @BeforeEach
    void setUp() {
        productId = UUID.randomUUID();
        product = new Product();
        product.setId(productId);
        product.setName("Nước suối Aqua 500ml");
        product.setStockQuantity(5);
        product.setReservedQuantity(2);

        order = new Order();
        order.setId(UUID.randomUUID());
        order.setProduct(product);
        order.setQuantity(1);
        order.setReservationHeld(true);
    }

    @Test
    @DisplayName("releaseReservation: bỏ qua khi đơn không giữ chỗ hoặc không có sản phẩm")
    void releaseReservation_skipsWhenNotHeldOrProductMissing() {
        order.setReservationHeld(false);
        assertThat(inventoryReservationService.releaseReservation(order, true, false)).isFalse();

        order.setReservationHeld(true);
        order.setProduct(null);
        assertThat(inventoryReservationService.releaseReservation(order, true, false)).isFalse();

        verifyNoInteractions(productRepository);
    }

    @Test
    @DisplayName("releaseReservation: giải phóng giữ chỗ thành công và mặc định quantity = 1 khi null")
    void releaseReservation_releasesSuccessfullyWithNullQuantityFallback() {
        order.setQuantity(null);
        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(product));

        boolean released = inventoryReservationService.releaseReservation(order, true, false);

        assertThat(released).isTrue();
        assertThat(order.isReservationHeld()).isFalse();
        assertThat(product.getReservedQuantity()).isEqualTo(1);
        verify(productRepository).save(product);
    }

    @Test
    @DisplayName("releaseReservation (strict): ném BusinessException PRODUCT_NOT_FOUND khi sản phẩm không tồn tại")
    void releaseReservation_strictThrowsWhenProductMissing() {
        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> inventoryReservationService.releaseReservation(order, true, false))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.PRODUCT_NOT_FOUND));

        verify(productRepository, never()).save(any());
    }

    @Test
    @DisplayName("releaseReservation (non-strict): dùng fallback findById khi lock query rỗng và trả false nếu không tìm thấy")
    void releaseReservation_nonStrictFallbackAndMissingProduct() {
        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.empty());
        when(productRepository.findById(productId)).thenReturn(Optional.empty());

        assertThat(inventoryReservationService.releaseReservation(order, false, true)).isFalse();
        verify(productRepository, never()).save(any());

        when(productRepository.findById(productId)).thenReturn(Optional.of(product));
        assertThat(inventoryReservationService.releaseReservation(order, false, true)).isTrue();
        assertThat(product.getReservedQuantity()).isEqualTo(1);
        verify(productRepository).save(product);
    }

    @Test
    @DisplayName("releaseReservation (strict): ném PRODUCT_OUT_OF_STOCK khi reservedQuantity < order.quantity")
    void releaseReservation_strictThrowsOnInconsistency() {
        product.setReservedQuantity(0);
        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> inventoryReservationService.releaseReservation(order, true, false))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.PRODUCT_OUT_OF_STOCK));

        assertThat(order.isReservationHeld()).isTrue();
        verify(productRepository, never()).save(any());
    }

    @Test
    @DisplayName("releaseReservation (non-strict): kẹp reservedQuantity về 0 khi clampOnInconsistency=true")
    void releaseReservation_clampsWhenConfigured() {
        product.setReservedQuantity(0);
        order.setQuantity(2);
        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(product));

        boolean released = inventoryReservationService.releaseReservation(order, false, true);

        assertThat(released).isTrue();
        assertThat(order.isReservationHeld()).isFalse();
        assertThat(product.getReservedQuantity()).isZero();
        verify(productRepository).save(product);
    }

    @Test
    @DisplayName("releaseReservation (non-strict): giữ nguyên và trả false khi clampOnInconsistency=false")
    void releaseReservation_returnsFalseWithoutClamping() {
        product.setReservedQuantity(0);
        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(product));

        boolean released = inventoryReservationService.releaseReservation(order, false, false);

        assertThat(released).isFalse();
        assertThat(order.isReservationHeld()).isTrue();
        assertThat(product.getReservedQuantity()).isZero();
        verify(productRepository, never()).save(any());
    }

    @Test
    @DisplayName("deductStockAndReleaseReservation: trừ tồn kho vật lý và xóa giữ chỗ thành công")
    void deductStockAndReleaseReservation_success() {
        order.setQuantity(2);
        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(product));

        inventoryReservationService.deductStockAndReleaseReservation(order);

        assertThat(product.getStockQuantity()).isEqualTo(3);
        assertThat(product.getReservedQuantity()).isZero();
        assertThat(order.isReservationHeld()).isFalse();
        verify(productRepository).save(product);
    }

    @Test
    @DisplayName("deductStockAndReleaseReservation: chỉ trừ tồn kho vật lý khi đơn không còn giữ chỗ")
    void deductStockAndReleaseReservation_whenReservationNotHeld() {
        order.setReservationHeld(false);
        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(product));

        inventoryReservationService.deductStockAndReleaseReservation(order);

        assertThat(product.getStockQuantity()).isEqualTo(4);
        assertThat(product.getReservedQuantity()).isEqualTo(2);
        verify(productRepository).save(product);
    }

    @Test
    @DisplayName("deductStockAndReleaseReservation: kẹp về 0 khi stockQuantity hoặc reservedQuantity bị thiếu")
    void deductStockAndReleaseReservation_clampsOnInconsistency() {
        product.setStockQuantity(0);
        product.setReservedQuantity(0);
        order.setQuantity(2);
        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.of(product));

        inventoryReservationService.deductStockAndReleaseReservation(order);

        assertThat(product.getStockQuantity()).isZero();
        assertThat(product.getReservedQuantity()).isZero();
        assertThat(order.isReservationHeld()).isFalse();
        verify(productRepository).save(product);
    }

    @Test
    @DisplayName("deductStockAndReleaseReservation: bỏ qua an toàn khi product null hoặc không tồn tại")
    void deductStockAndReleaseReservation_skipsWhenProductMissing() {
        order.setProduct(null);
        inventoryReservationService.deductStockAndReleaseReservation(order);
        verifyNoInteractions(productRepository);

        order.setProduct(product);
        when(productRepository.findByIdForUpdate(productId)).thenReturn(Optional.empty());
        when(productRepository.findById(productId)).thenReturn(Optional.empty());
        inventoryReservationService.deductStockAndReleaseReservation(order);
        verify(productRepository, never()).save(any());
    }
}
