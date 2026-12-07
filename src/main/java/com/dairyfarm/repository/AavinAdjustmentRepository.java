package com.dairyfarm.repository;

import com.dairyfarm.model.AavinAdjustment;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AavinAdjustmentRepository extends JpaRepository<AavinAdjustment, UUID> {
    List<AavinAdjustment> findAllByFarm_UuidAndSettlement_Uuid(UUID farm, UUID settlement);
    List<AavinAdjustment> findAllByFarm_UuidAndSettlement_PeriodEndBetweenOrderBySettlement_PeriodEndAscCreatedAtAsc(
            UUID farm, LocalDate from, LocalDate to);
}
