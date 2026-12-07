package com.dairyfarm.service;

import com.dairyfarm.dto.AnimalDtos;
import com.dairyfarm.exception.NotFoundException;
import com.dairyfarm.model.Animal;
import com.dairyfarm.model.BreedingRecord;
import com.dairyfarm.model.CalfBirth;
import com.dairyfarm.model.CalvingRecord;
import com.dairyfarm.model.FeedConsumption;
import com.dairyfarm.model.HealthRecord;
import com.dairyfarm.model.HeatDetection;
import com.dairyfarm.model.MilkProduction;
import com.dairyfarm.model.PregnancyExam;
import com.dairyfarm.model.VaccinationRecord;
import com.dairyfarm.repository.AnimalRepository;
import com.dairyfarm.repository.BreedingRepository;
import com.dairyfarm.repository.CalfBirthRepository;
import com.dairyfarm.repository.CalvingRepository;
import com.dairyfarm.repository.FeedConsumptionRepository;
import com.dairyfarm.repository.HealthRecordRepository;
import com.dairyfarm.repository.HeatDetectionRepository;
import com.dairyfarm.repository.MilkProductionRepository;
import com.dairyfarm.repository.PregnancyExamRepository;
import com.dairyfarm.repository.VaccinationRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CowReportService {
    private final AnimalRepository animals;
    private final MilkProductionRepository milk;
    private final BreedingRepository breeding;
    private final HeatDetectionRepository heat;
    private final PregnancyExamRepository pregnancy;
    private final CalvingRepository calving;
    private final CalfBirthRepository calves;
    private final HealthRecordRepository health;
    private final VaccinationRepository vaccinations;
    private final FeedConsumptionRepository feed;
    private final CurrentUserService currentUser;
    private final DocumentExportService exports;

    public CowReportService(AnimalRepository animals, MilkProductionRepository milk,
                            BreedingRepository breeding, HeatDetectionRepository heat,
                            PregnancyExamRepository pregnancy, CalvingRepository calving,
                            CalfBirthRepository calves, HealthRecordRepository health,
                            VaccinationRepository vaccinations, FeedConsumptionRepository feed,
                            CurrentUserService currentUser, DocumentExportService exports) {
        this.animals = animals;
        this.milk = milk;
        this.breeding = breeding;
        this.heat = heat;
        this.pregnancy = pregnancy;
        this.calving = calving;
        this.calves = calves;
        this.health = health;
        this.vaccinations = vaccinations;
        this.feed = feed;
        this.currentUser = currentUser;
        this.exports = exports;
    }

    @Transactional(readOnly = true)
    public AnimalDtos.PerformanceResponse performance(UUID uuid, LocalDate from, LocalDate to) {
        Animal cow = animal(uuid);
        LocalDate reportingFrom = from == null ? cow.getCreatedAt().atZone(java.time.ZoneOffset.UTC).toLocalDate() : from;
        LocalDate reportingTo = to == null ? LocalDate.now() : to;
        if (reportingTo.isBefore(reportingFrom)) throw new IllegalArgumentException("Report end date cannot precede start date.");

        List<MilkProduction> production = milk.findAllByFarm_UuidAndAnimal_UuidAndProductionDateBetweenOrderByProductionDateAscSessionAsc(
                currentUser.farmUuid(), uuid, reportingFrom, reportingTo);
        BigDecimal total = production.stream().map(MilkProduction::getQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<LocalDate, BigDecimal> daily = new LinkedHashMap<>();
        for (MilkProduction row : production) {
            daily.merge(row.getProductionDate(), row.getQuantity(), BigDecimal::add);
        }
        BigDecimal average = daily.isEmpty() ? BigDecimal.ZERO
                : total.divide(BigDecimal.valueOf(daily.size()), 2, RoundingMode.HALF_UP);
        BigDecimal peak = daily.values().stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        LocalDate latestDate = daily.isEmpty() ? null : daily.keySet().stream().max(LocalDate::compareTo).orElse(null);
        BigDecimal currentDaily = latestDate == null ? BigDecimal.ZERO : daily.get(latestDate);

        List<CalvingRecord> calvingRecords = calving.findAllByFarm_UuidAndMother_UuidOrderByActualDeliveryDateDescCreatedAtDesc(
                currentUser.farmUuid(), uuid);
        int calfCount = 0;
        for (CalvingRecord record : calvingRecords) {
            calfCount += calves.findAllByCalving_UuidAndVoidedFalseOrderByCreatedAtAsc(record.getUuid()).size();
        }

        List<AnimalDtos.BreedingRow> breedingHistory = new ArrayList<>();
        for (BreedingRecord row : breeding.findAllByFarm_UuidAndAnimal_UuidOrderByBreedingDateDescCreatedAtDesc(
                currentUser.farmUuid(), uuid)) {
            if (row.getBreedingDate().isBefore(reportingFrom) || row.getBreedingDate().isAfter(reportingTo)) continue;
            String bull = row.getBull() == null ? null : row.getBull().getTagNumber();
            String details = (bull == null ? "" : "Bull: " + bull + "; ")
                    + (row.getSemenIdentification() == null ? "" : "Semen: " + row.getSemenIdentification() + "; ")
                    + (row.getTechnicianName() == null ? "" : "Technician: " + row.getTechnicianName());
            breedingHistory.add(new AnimalDtos.BreedingRow(row.getBreedingDate(), row.getMethod().name(),
                    details.isBlank() ? "Recorded breeding" : details, "Recorded"));
        }
        for (HeatDetection row : heat.findAllByFarm_UuidAndAnimal_UuidOrderByDetectionDateDescCreatedAtDesc(
                currentUser.farmUuid(), uuid)) {
            if (row.getDetectionDate().isBefore(reportingFrom) || row.getDetectionDate().isAfter(reportingTo)) continue;
            breedingHistory.add(new AnimalDtos.BreedingRow(row.getDetectionDate(), "HEAT_DETECTION",
                    row.getSymptoms(), "Observed"));
        }
        for (PregnancyExam row : pregnancy.findAllByFarm_UuidAndAnimal_UuidOrderByExamDateDescCreatedAtDesc(
                currentUser.farmUuid(), uuid)) {
            if (row.getExamDate().isBefore(reportingFrom) || row.getExamDate().isAfter(reportingTo)) continue;
            breedingHistory.add(new AnimalDtos.BreedingRow(row.getExamDate(), "PREGNANCY_" + row.getTestType().name(),
                    row.getNotes() == null ? "Pregnancy examination" : row.getNotes(), row.getResult().name()));
        }
        breedingHistory.sort((a, b) -> b.date().compareTo(a.date()));

        List<AnimalDtos.HealthRow> healthHistory = new ArrayList<>();
        for (HealthRecord row : health.findAllByFarm_UuidAndAnimal_UuidOrderByTreatmentStartDateDescCreatedAtDesc(
                currentUser.farmUuid(), uuid)) {
            LocalDate date = row.getTreatmentStartDate();
            if (date != null && (date.isBefore(reportingFrom) || date.isAfter(reportingTo))) continue;
            String details = row.getDiseaseName() == null ? row.getTreatmentDetails() : row.getDiseaseName();
            healthHistory.add(new AnimalDtos.HealthRow(date,
                    "TREATMENT", details == null ? "Medical record" : details,
                    row.getVeterinarianName(), row.getTreatmentEndDate() == null ? "In progress / status not recorded"
                            : "Treatment ended " + row.getTreatmentEndDate()));
        }
        for (VaccinationRecord row : vaccinations.findAllByFarm_UuidAndAnimal_UuidOrderByVaccinationDateDescCreatedAtDesc(
                currentUser.farmUuid(), uuid)) {
            if (row.getVaccinationDate().isBefore(reportingFrom) || row.getVaccinationDate().isAfter(reportingTo)) continue;
            healthHistory.add(new AnimalDtos.HealthRow(row.getVaccinationDate(), "VACCINATION",
                    row.getVaccineName() + (row.getDose() == null ? "" : " · " + row.getDose()),
                    row.getAdministeredBy(), row.getNextVaccinationDate() == null
                            ? "Completed" : "Next due " + row.getNextVaccinationDate()));
        }
        healthHistory.sort((a, b) -> {
            if (a.date() == null) return 1;
            if (b.date() == null) return -1;
            return b.date().compareTo(a.date());
        });

        List<AnimalDtos.FeedRow> feedHistory = feed.findAllByFarm_UuidAndAnimal_UuidAndDateBetweenOrderByDateDesc(
                currentUser.farmUuid(), uuid, reportingFrom, reportingTo).stream()
                .map(row -> new AnimalDtos.FeedRow(row.getDate(), row.getItem().getName(),
                        row.getQuantity(), row.getNotes()))
                .toList();

        List<AnimalDtos.LactationRow> lactations = new ArrayList<>();
        for (CalvingRecord calvingRecord : calvingRecords) {
            LocalDate lactationEnd = calvingRecord.getActualDeliveryDate();
            LocalDate start = lactationEnd;
            List<MilkProduction> lactationMilk = production.stream()
                    .filter(row -> !row.getProductionDate().isBefore(start)
                            && !row.getProductionDate().isAfter(reportingTo))
                    .toList();
            BigDecimal lactationTotal = lactationMilk.stream().map(MilkProduction::getQuantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            Map<LocalDate, BigDecimal> lactationDaily = new LinkedHashMap<>();
            lactationMilk.forEach(row -> lactationDaily.merge(row.getProductionDate(), row.getQuantity(), BigDecimal::add));
            BigDecimal lactationPeak = lactationDaily.values().stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
            LocalDate lactationPeakDate = lactationDaily.entrySet().stream()
                    .filter(entry -> entry.getValue().compareTo(lactationPeak) == 0)
                    .map(Map.Entry::getKey).findFirst().orElse(null);
            BigDecimal lactationAverage = lactationDaily.isEmpty() ? BigDecimal.ZERO
                    : lactationTotal.divide(BigDecimal.valueOf(lactationDaily.size()), 2, RoundingMode.HALF_UP);
            lactations.add(new AnimalDtos.LactationRow(lactationEnd, lactationTotal,
                    lactationAverage, lactationPeak, lactationPeakDate));
        }

        int age = cow.getDateOfBirth() == null ? 0 : Period.between(cow.getDateOfBirth(), LocalDate.now()).getYears();
        String currentHealth = healthHistory.isEmpty() ? "No health/treatment status recorded"
                : healthHistory.get(0).status();
        List<AnimalDtos.YieldRow> monthly = new ArrayList<>();
        Map<String, BigDecimal> monthTotals = new LinkedHashMap<>();
        for (Map.Entry<LocalDate, BigDecimal> entry : daily.entrySet()) {
            String month = entry.getKey().toString().substring(0, 7);
            monthTotals.merge(month, entry.getValue(), BigDecimal::add);
        }
        monthTotals.forEach((month, amount) -> monthly.add(
                new AnimalDtos.YieldRow(LocalDate.parse(month + "-01"), "MONTHLY", amount)));

        return new AnimalDtos.PerformanceResponse(AnimalService.response(cow), age, reportingFrom, reportingTo,
                total, currentDaily, average, peak, null, null,
                lactationRecordsCount(calvingRecords), calvingRecords.size(), calfCount,
                cow.getPregnancyStatus(), currentHealth,
                "Milk quality not recorded in the existing cow/yield entities",
                monthly, lactations, breedingHistory, healthHistory, feedHistory);
    }

    @Transactional(readOnly = true)
    public byte[] reportPdf(UUID uuid, LocalDate from, LocalDate to, boolean includeMilk,
                            boolean includeBreeding, boolean includeHealth, boolean includeFeed) {
        AnimalDtos.PerformanceResponse data = performance(uuid, from, to);
        List<String> header = new ArrayList<>();
        header.add("Reporting period: " + data.reportingFrom() + " to " + data.reportingTo());
        header.add("Cow: " + safe(data.cow().name()) + " | Tag: " + data.cow().tagNumber());
        header.add("Breed: " + safe(data.cow().breedName()) + " | Age: " + data.ageYears() + " years");
        header.add("Status: " + data.cow().status() + " | Pregnancy: " + data.pregnancyStatus());
        header.add("Report generated: " + LocalDate.now());
        header.add("Actual values are from recorded farm data. Missing quality/lactation records are not estimated.");

        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Section", "Metric", "Actual recorded value"});
        rows.add(new String[]{"Overview", "Total Recorded Milk Production", DocumentExportService.num(data.totalRecordedMilk()) + " L"});
        rows.add(new String[]{"Overview", "Latest Recorded Daily Yield", DocumentExportService.num(data.currentDailyMilk()) + " L"});
        rows.add(new String[]{"Overview", "Average Daily Yield", DocumentExportService.num(data.averageDailyMilk()) + " L"});
        rows.add(new String[]{"Overview", "Peak Daily Yield", DocumentExportService.num(data.peakDailyMilk()) + " L"});
        rows.add(new String[]{"Overview", "Calving count", String.valueOf(data.calvingCount())});
        rows.add(new String[]{"Overview", "Calf count", String.valueOf(data.calfCount())});
        rows.add(new String[]{"Milk quality", "Fat / SNF", data.averageFat() == null ? "Not recorded" : data.averageFat() + " / " + data.averageSnf()});
        if (includeMilk) {
            for (AnimalDtos.YieldRow row : data.monthlyProduction()) {
                rows.add(new String[]{"Milk production", "Monthly " + row.date(), DocumentExportService.num(row.quantity()) + " L"});
            }
            for (AnimalDtos.LactationRow row : data.lactations()) {
                rows.add(new String[]{"Lactation", "Calving " + row.calvingDate(),
                        "Total " + DocumentExportService.num(row.totalMilk()) + " L"});
            }
        }
        if (includeBreeding) for (AnimalDtos.BreedingRow row : data.breedingHistory()) {
            rows.add(new String[]{"Breeding", row.date() + " " + row.type(), row.details() + " | " + row.result()});
        }
        if (includeHealth) for (AnimalDtos.HealthRow row : data.healthHistory()) {
            rows.add(new String[]{"Health", row.date() == null ? "Date not recorded" : row.date().toString(),
                    row.type() + ": " + row.details() + " | " + row.status()});
        }
        if (includeFeed) for (AnimalDtos.FeedRow row : data.feedHistory()) {
            rows.add(new String[]{"Feed", row.date().toString(),
                    row.feed() + " " + DocumentExportService.num(row.quantity()) + " kg | " + safe(row.notes())});
        }
        rows.add(new String[]{"Disclaimer", "Report notice",
                "Generated from RAXVORA FARMS records; not an independent veterinary certification."});

        return exports.buildPdf("COMPLETE COW PERFORMANCE REPORT",
                safe(data.cow().farmUuid() == null ? "RAXVORA FARMS" : "RAXVORA FARMS"),
                header, rows, List.of("Page data is generated on demand from recorded database values."),
                new float[]{74f, 142f, 290f});
    }

    private Animal animal(UUID uuid) {
        return animals.findByUuidAndFarm_UuidAndArchivedFalse(uuid, currentUser.farmUuid())
                .orElseThrow(() -> new NotFoundException("Cow not found."));
    }
    private static int lactationRecordsCount(List<CalvingRecord> records) { return records.size(); }
    private static String safe(String value) { return value == null || value.isBlank() ? "Not recorded" : value; }
}
