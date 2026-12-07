package com.dairyfarm.repository;

import com.dairyfarm.model.FinanceTransaction;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface FinanceTransactionRepository extends JpaRepository<FinanceTransaction, UUID>, JpaSpecificationExecutor<FinanceTransaction> {
    Page<FinanceTransaction> findAllByFarm_UuidAndDateBetweenOrderByDateDescCreatedAtDesc(
            UUID farm, LocalDate from, LocalDate to, Pageable pageable);
    Page<FinanceTransaction> findAllByFarm_UuidAndDateBetweenAndTypeOrderByDateDescCreatedAtDesc(
            UUID farm, LocalDate from, LocalDate to, com.dairyfarm.model.FinanceType type, Pageable pageable);
    Page<FinanceTransaction> findAllByFarm_UuidAndDateBetweenAndAccount_UuidOrderByDateDescCreatedAtDesc(
            UUID farm, LocalDate from, LocalDate to, UUID account, Pageable pageable);
    Page<FinanceTransaction> findAllByFarm_UuidAndDateBetweenAndCategoryOrderByDateDescCreatedAtDesc(
            UUID farm, LocalDate from, LocalDate to, com.dairyfarm.model.FinanceCategory category, Pageable pageable);
    java.util.Optional<FinanceTransaction> findByUuidAndFarm_Uuid(UUID uuid, UUID farm);
    List<FinanceTransaction> findAllByFarm_UuidOrderByDateAscCreatedAtAsc(UUID farm);
    List<FinanceTransaction> findAllByFarm_UuidAndDateBetweenOrderByDateDescCreatedAtDesc(
            UUID farm, LocalDate from, LocalDate to);
    List<FinanceTransaction> findAllByFarm_UuidAndAccount_Uuid(UUID farm, UUID account);
    List<FinanceTransaction> findAllByFarm_UuidAndAccount_UuidAndDateBetween(
            UUID farm, UUID account, LocalDate from, LocalDate to);
    boolean existsByRecurringTemplate_UuidAndOccurrenceDate(UUID template, LocalDate date);
}
