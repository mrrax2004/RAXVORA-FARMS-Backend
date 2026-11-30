package com.dairyfarm.repository;

import com.dairyfarm.model.TransactionNumberSequence;
import com.dairyfarm.model.TransactionNumberType;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;

public interface TransactionNumberSequenceRepository extends JpaRepository<TransactionNumberSequence, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from TransactionNumberSequence s where s.farm.uuid = :farmUuid and s.type = :type and s.year = :year")
    Optional<TransactionNumberSequence> findLocked(@Param("farmUuid") UUID farmUuid,
            @Param("type") TransactionNumberType type, @Param("year") int year);
}
