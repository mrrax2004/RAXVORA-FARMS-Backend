package com.dairyfarm.repository;
import com.dairyfarm.model.CustomerPayment;
import com.dairyfarm.model.PaymentVerificationStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
public interface CustomerPaymentRepository extends JpaRepository<CustomerPayment, UUID> {
    Page<CustomerPayment> findAllByFarm_UuidAndVerificationStatusOrderByCreatedAtDesc(
            UUID farm, PaymentVerificationStatus status, Pageable pageable);
    java.util.Optional<CustomerPayment> findByUuidAndFarm_Uuid(UUID uuid, UUID farm);
    Page<CustomerPayment> findAllByFarm_UuidOrderByPaymentDateDescCreatedAtDesc(UUID farm, Pageable pageable);
    Page<CustomerPayment> findAllByFarm_UuidAndCustomer_UuidOrderByPaymentDateDescCreatedAtDesc(UUID farm, UUID customer, Pageable pageable);
    boolean existsByFarm_UuidAndTransactionReference(UUID farm, String transactionReference);
    Page<CustomerPayment> findAllByFarm_UuidAndPaymentDateBetween(UUID farm, LocalDate from, LocalDate to, Pageable pageable);
    java.util.List<CustomerPayment> findAllByFarm_UuidAndPaymentDateBetween(UUID farm, LocalDate from, LocalDate to);
    Page<CustomerPayment> findAllByFarm_UuidAndCustomer_UuidAndPaymentDateBetween(UUID farm, UUID customer, LocalDate from, LocalDate to, Pageable pageable);
    @Query("select coalesce(sum(p.amount),0) from CustomerPayment p where p.sale.uuid=:sale and p.verificationStatus=com.dairyfarm.model.PaymentVerificationStatus.VERIFIED")
    BigDecimal paidForSale(@Param("sale") UUID sale);
    @Query("select coalesce(sum(p.amount),0) from CustomerPayment p where p.bill.uuid=:bill and p.verificationStatus=com.dairyfarm.model.PaymentVerificationStatus.VERIFIED")
    BigDecimal paidForBill(@Param("bill") UUID bill);
    @Query("select coalesce(sum(p.amount),0) from CustomerPayment p where p.sale.uuid=:sale and p.verificationStatus=com.dairyfarm.model.PaymentVerificationStatus.PENDING_VERIFICATION")
    BigDecimal pendingForSale(@Param("sale") UUID sale);
    @Query("select coalesce(sum(p.amount),0) from CustomerPayment p where p.bill.uuid=:bill and p.verificationStatus=com.dairyfarm.model.PaymentVerificationStatus.PENDING_VERIFICATION")
    BigDecimal pendingForBill(@Param("bill") UUID bill);
    @Query("select coalesce(sum(p.amount),0) from CustomerPayment p where p.customer.uuid=:customer and p.verificationStatus=com.dairyfarm.model.PaymentVerificationStatus.PENDING_VERIFICATION")
    BigDecimal pendingForCustomer(@Param("customer") UUID customer);
    @Query("select coalesce((select sum(s.totalAmount) from MilkSale s where s.customer.uuid=:customer),0) + " +
            "coalesce((select sum(b.totalAmount + b.adjustmentAmount) from MilkBill b where b.customer.uuid=:customer),0) - " +
            "coalesce((select sum(p.amount) from CustomerPayment p where p.customer.uuid=:customer and p.verificationStatus=com.dairyfarm.model.PaymentVerificationStatus.VERIFIED),0)")
    BigDecimal outstanding(@Param("customer") UUID customer);
    @Query("select coalesce((select sum(s.totalAmount) from MilkSale s where s.farm.uuid=:farm),0) + " +
            "coalesce((select sum(b.totalAmount + b.adjustmentAmount) from MilkBill b where b.farm.uuid=:farm),0) - " +
            "coalesce((select sum(p.amount) from CustomerPayment p where p.farm.uuid=:farm and p.verificationStatus=com.dairyfarm.model.PaymentVerificationStatus.VERIFIED),0)")
    BigDecimal farmOutstanding(@Param("farm") UUID farm);
}
