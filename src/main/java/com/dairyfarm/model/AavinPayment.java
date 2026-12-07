package com.dairyfarm.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "buyer_payments", uniqueConstraints = @jakarta.persistence.UniqueConstraint(
        name = "uq_buyer_payment_transaction_number", columnNames = {"farm_uuid", "transaction_number"}),
        indexes = @jakarta.persistence.Index(name = "idx_aavin_payment_verification",
                columnList = "farm_uuid,verification_status,created_at"))
public class AavinPayment extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "farm_uuid", nullable = false)
    private Farm farm;
    @Column(name = "transaction_number", length = 32)
    private String transactionNumber;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "settlement_uuid", nullable = false)
    private AavinSettlement settlement;
    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;
    @Column(name = "payment_reference", length = 160)
    private String paymentReference;
    @Column(length = 1000)
    private String notes;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recorded_by_uuid", nullable = false)
    private AppUser recordedBy;
    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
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
    public String getTransactionNumber() { return transactionNumber; }
    public void setTransactionNumber(String value) { transactionNumber = value; }
    public AavinSettlement getSettlement() { return settlement; }
    public void setSettlement(AavinSettlement value) { settlement = value; }
    public LocalDate getPaymentDate() { return paymentDate; }
    public void setPaymentDate(LocalDate value) { paymentDate = value; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal value) { amount = value; }
    public String getPaymentReference() { return paymentReference; }
    public void setPaymentReference(String value) { paymentReference = value; }
    public String getNotes() { return notes; }
    public void setNotes(String value) { notes = value; }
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
