package com.dairyfarm.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "transaction_number_sequences", uniqueConstraints = @UniqueConstraint(
        name = "uq_transaction_number_sequence", columnNames = {"farm_uuid", "sequence_type", "sequence_year"}))
public class TransactionNumberSequence extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "farm_uuid", nullable = false, foreignKey = @ForeignKey(name = "fk_transaction_number_sequence_farm"))
    private Farm farm;

    @Enumerated(EnumType.STRING)
    @Column(name = "sequence_type", nullable = false, length = 3)
    private TransactionNumberType type;

    @Column(name = "sequence_year", nullable = false)
    private int year;

    @Column(name = "current_value", nullable = false)
    private long currentValue;

    public Farm getFarm() { return farm; }
    public void setFarm(Farm farm) { this.farm = farm; }
    public TransactionNumberType getType() { return type; }
    public void setType(TransactionNumberType type) { this.type = type; }
    public int getYear() { return year; }
    public void setYear(int year) { this.year = year; }
    public long getCurrentValue() { return currentValue; }
    public void setCurrentValue(long currentValue) { this.currentValue = currentValue; }
}
