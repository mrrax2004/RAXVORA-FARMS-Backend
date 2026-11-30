package com.dairyfarm.service;

import com.dairyfarm.exception.NotFoundException;
import com.dairyfarm.model.Farm;
import com.dairyfarm.model.TransactionNumberSequence;
import com.dairyfarm.model.TransactionNumberType;
import com.dairyfarm.repository.FarmRepository;
import com.dairyfarm.repository.TransactionNumberSequenceRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Locale;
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

    public TransactionNumberService(FarmRepository farms, TransactionNumberSequenceRepository sequences, Clock clock) {
        this.farms = farms;
        this.sequences = sequences;
        this.clock = clock;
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
        long nextValue = Math.addExact(sequence.getCurrentValue(), 1L);
        sequence.setCurrentValue(nextValue);
        sequences.saveAndFlush(sequence);
        return String.format(Locale.ROOT, "%s-%04d-%06d", type.name(), year, nextValue);
    }
}
