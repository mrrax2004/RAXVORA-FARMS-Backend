package com.dairyfarm.service;

import com.dairyfarm.exception.NotFoundException;
import com.dairyfarm.model.Farm;
import com.dairyfarm.model.TransactionNumberSequence;
import com.dairyfarm.model.TransactionNumberType;
import com.dairyfarm.repository.FarmRepository;
import com.dairyfarm.repository.TransactionNumberSequenceRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Allocates farm-scoped, type-scoped calendar-year numbers inside the caller's transaction. */
@Service
public class TransactionNumberService {
    private final FarmRepository farms;
    private final TransactionNumberSequenceRepository sequences;
    private final Clock clock;
    private final EntityManager entityManager;

    public TransactionNumberService(FarmRepository farms, TransactionNumberSequenceRepository sequences, Clock clock,
            EntityManager entityManager) {
        this.farms = farms;
        this.sequences = sequences;
        this.clock = clock;
        this.entityManager = entityManager;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String next(Farm farm, TransactionNumberType type, LocalDate transactionDate) {
        if (type == null) throw new IllegalArgumentException("Transaction number type is required.");
        Farm lockedFarm = farms.findLockedByUuid(farm.getUuid())
                .orElseThrow(() -> new NotFoundException("Farm not found."));
        int year = (transactionDate == null ? LocalDate.now(clock) : transactionDate).getYear();
        TransactionNumberSequence sequence = sequences.findLocked(lockedFarm.getUuid(), type, year).orElseGet(() -> {
            TransactionNumberSequence created = new TransactionNumberSequence();
            created.setFarm(lockedFarm);
            created.setType(type);
            created.setYear(year);
            created.setCurrentValue(0);
            return created;
        });
        sequence.setCurrentValue(Math.max(sequence.getCurrentValue(), latestExistingValue(lockedFarm, type, year)));
        long nextValue = Math.addExact(sequence.getCurrentValue(), 1L);
        sequence.setCurrentValue(nextValue);
        sequences.saveAndFlush(sequence);
        return String.format(Locale.ROOT, "%s-%04d-%06d", type.name(), year, nextValue);
    }

    private long latestExistingValue(Farm farm, TransactionNumberType type, int year) {
        List<NumberSource> sources = switch(type) {
            case MPR -> List.of(new NumberSource("milk_production", "transaction_number"));
            case MST -> List.of(new NumberSource("milk_stock_transactions", "transaction_number"));
            case CSP -> List.of(new NumberSource("milk_supplies", "transaction_number"));
            case DLV -> List.of(new NumberSource("milk_deliveries", "transaction_number"));
            case INV -> List.of(new NumberSource("milk_sales", "invoice_number"),
                    new NumberSource("milk_bills", "invoice_number"));
            case RCP -> List.of(new NumberSource("customer_payments", "transaction_number"),
                    new NumberSource("buyer_payments", "transaction_number"),
                    new NumberSource("finance_transactions", "transaction_number"));
            case SAL -> List.of(new NumberSource("milk_sales", "transaction_number"));
            case ADJ -> List.of(new NumberSource("milk_stock_transactions", "transaction_number"),
                    new NumberSource("farm_inventory_transactions", "transaction_number"));
            case PRC -> List.of();
        };
        if(sources.isEmpty()) return 0;
        String union=sources.stream().map(source->"SELECT "+source.column()+" AS number FROM "+source.table()
                +" WHERE farm_uuid=:farm AND "+source.column()+" LIKE :pattern").collect(Collectors.joining(" UNION ALL "));
        Object latest=entityManager.createNativeQuery("SELECT MAX(history.number) FROM ("+union+") history")
                .setParameter("farm",farm.getUuid())
                .setParameter("pattern",type.name()+"-"+year+"-%")
                .getSingleResult();
        if(latest==null) return 0;
        String number=latest.toString();
        try {
            return Long.parseLong(number.substring(number.lastIndexOf('-')+1));
        } catch(NumberFormatException | IndexOutOfBoundsException e) {
            throw new IllegalStateException("Existing "+type+" transaction number has an invalid sequence: "+number,e);
        }
    }

    private record NumberSource(String table,String column) {}
}
