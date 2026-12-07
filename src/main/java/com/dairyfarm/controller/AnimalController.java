package com.dairyfarm.controller;

import com.dairyfarm.dto.AnimalDtos;
import com.dairyfarm.model.AnimalStatus;
import com.dairyfarm.model.AnimalType;
import com.dairyfarm.model.Gender;
import com.dairyfarm.service.AnimalService;
import jakarta.validation.Valid;
import java.util.UUID;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/animals")
@PreAuthorize("hasAnyRole('ADMIN','MANAGER','WORKER')")
public class AnimalController {
    private final AnimalService animals;
    private final com.dairyfarm.service.CowReportService reports;
    public AnimalController(AnimalService animals, com.dairyfarm.service.CowReportService reports) {
        this.animals = animals;
        this.reports = reports;
    }
    @PostMapping @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public AnimalDtos.Response create(@Valid @RequestBody AnimalDtos.Request request) { return animals.create(request); }
    @GetMapping
    public Page<AnimalDtos.Response> list(@RequestParam(required = false) String search,
            @RequestParam(required = false) AnimalType type, @RequestParam(required = false) Gender gender,
            @RequestParam(required = false) UUID breedUuid, @RequestParam(required = false) AnimalStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "4") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy, @RequestParam(defaultValue = "desc") String direction) {
        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, 100);
        Sort sort = Sort.by("asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC,
                java.util.Set.of("createdAt", "updatedAt", "tagNumber", "name", "dateOfBirth", "status").contains(sortBy)
                        ? sortBy : "createdAt");
        return animals.list(search, type, gender, breedUuid, status, PageRequest.of(safePage, safeSize, sort));
    }
    @GetMapping("/{uuid}")
    public AnimalDtos.Response get(@PathVariable UUID uuid) { return animals.get(uuid); }
    @GetMapping("/{uuid}/performance")
    public AnimalDtos.PerformanceResponse performance(@PathVariable UUID uuid,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to) {
        return reports.performance(uuid, from, to);
    }
    @GetMapping("/{uuid}/report.pdf")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> reportPdf(@PathVariable UUID uuid,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue="true") boolean milk,
            @RequestParam(defaultValue="true") boolean breeding,
            @RequestParam(defaultValue="true") boolean health,
            @RequestParam(defaultValue="true") boolean feed) {
        byte[] pdf = reports.reportPdf(uuid, from, to, milk, breeding, health, feed);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"cow-report-" + uuid + ".pdf\"")
                .body(pdf);
    }
    @PutMapping("/{uuid}") @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public AnimalDtos.Response update(@PathVariable UUID uuid, @Valid @RequestBody AnimalDtos.Request request) {
        return animals.update(uuid, request);
    }
    @PatchMapping("/{uuid}/status") @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WORKER')")
    public AnimalDtos.Response status(@PathVariable UUID uuid, @Valid @RequestBody AnimalDtos.StatusRequest request) {
        return animals.status(uuid, request.status());
    }
    @DeleteMapping("/{uuid}") @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    public void archive(@PathVariable UUID uuid) { animals.archive(uuid); }
}
