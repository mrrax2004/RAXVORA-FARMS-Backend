package com.dairyfarm.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "supplier_payments", indexes = @jakarta.persistence.Index(
        name = "idx_supplier_payment_verification", columnList = "farm_uuid,verification_status,created_at"))
public class SupplierPayment extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "farm_uuid", nullable = false)
    private Farm farm;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_uuid", nullable = false)
    private FeedPurchase purchase;
    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;
    @Column(name = "payment_method", nullable = false, length = 20)
    private String paymentMethod;
    @Column(name = "reference_number", length = 120)
    private String referenceNumber;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recorded_by_uuid", nullable = false)
    private AppUser recordedBy;
    @Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 24)
    private PaymentVerificationStatus verificationStatus = PaymentVerificationStatus.VERIFIED;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "verified_by_uuid")
    private AppUser verifiedBy;
    @Column(name = "verified_at")
    private java.time.Instant verifiedAt;
    @Column(name = "rejection_reason", length = 1000)
    private String rejectionReason;
    public Farm getFarm() { return farm; }
    public void setFarm(Farm value) { farm = value; }
    public FeedPurchase getPurchase() { return purchase; }
    public void setPurchase(FeedPurchase value) { purchase = value; }
    public LocalDate getPaymentDate() { return paymentDate; }
    public void setPaymentDate(LocalDate value) { paymentDate = value; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal value) { amount = value; }
    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String value) { paymentMethod = value; }
    public String getReferenceNumber() { return referenceNumber; }
    public void setReferenceNumber(String value) { referenceNumber = value; }
    public AppUser getRecordedBy() { return recordedBy; }
    public void setRecordedBy(AppUser value) { recordedBy = value; }
    public PaymentVerificationStatus getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(PaymentVerificationStatus value) { verificationStatus = value; }
    public AppUser getVerifiedBy() { return verifiedBy; }
    public void setVerifiedBy(AppUser value) { verifiedBy = value; }
    public java.time.Instant getVerifiedAt() { return verifiedAt; }
    public void setVerifiedAt(java.time.Instant value) { verifiedAt = value; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String value) { rejectionReason = value; }
}
