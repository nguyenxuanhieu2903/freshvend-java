package com.vendingmachine.payment.repository;

import com.vendingmachine.payment.entity.PaymentTransaction;
import com.vendingmachine.payment.entity.VerificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, UUID> {

    boolean existsByProviderAndProviderTransactionId(String provider, String providerTransactionId);

    Optional<PaymentTransaction> findByProviderAndProviderTransactionId(String provider, String providerTransactionId);

    List<PaymentTransaction> findByOrderId(UUID orderId);

    List<PaymentTransaction> findByTransferReference(String transferReference);

    @Query("SELECT DISTINCT p.order.id FROM PaymentTransaction p " +
           "WHERE p.order.id IN :orderIds AND p.verificationStatus = :status")
    Set<UUID> findOrderIdsByOrderIdInAndVerificationStatus(@Param("orderIds") Collection<UUID> orderIds,
                                                           @Param("status") VerificationStatus status);
}
