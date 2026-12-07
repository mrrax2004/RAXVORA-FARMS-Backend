package com.dairyfarm.repository;

import com.dairyfarm.model.SupplierPayment;
import com.dairyfarm.model.PaymentVerificationStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SupplierPaymentRepository extends JpaRepository<SupplierPayment, UUID> {
    Page<SupplierPayment> findAllByFarm_UuidAndVerificationStatusOrderByCreatedAtDesc(
            UUID farm, PaymentVerificationStatus status, Pageable pageable);
    java.util.Optional<SupplierPayment> findByUuidAndFarm_Uuid(UUID uuid, UUID farm);
    @org.springframework.data.jpa.repository.Query("select coalesce(sum(p.amount),0) from SupplierPayment p where p.farm.uuid=:farm and p.purchase.uuid=:purchase and p.verificationStatus=com.dairyfarm.model.PaymentVerificationStatus.PENDING_VERIFICATION")
    java.math.BigDecimal pendingForPurchase(@org.springframework.data.repository.query.Param("farm") UUID farm,
            @org.springframework.data.repository.query.Param("purchase") UUID purchase);
    List<SupplierPayment> findAllByFarm_UuidAndPurchase_UuidOrderByPaymentDateAscCreatedAtAsc(UUID farm, UUID purchase);
}
