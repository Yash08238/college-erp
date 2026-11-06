package com.college.erp.academic.controller;

import com.college.erp.academic.dto.AcademicYearRequest;
import com.college.erp.academic.dto.AcademicYearResponse;
import com.college.erp.academic.service.AcademicYearService;
import com.college.erp.common.api.ApiResponse;
import com.college.erp.common.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/api/v1/academic-years")
@Tag(name = "Academic years")
public class AcademicYearController {

    private final AcademicYearService academicYearService;

    public AcademicYearController(AcademicYearService academicYearService) {
        this.academicYearService = academicYearService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List academic years with pagination, search and active filter")
    public ResponseEntity<ApiResponse<PageResponse<AcademicYearResponse>>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active) {
        return ResponseEntity.ok(ApiResponse.ok(academicYearService.list(page, size, sort, search, active)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get one academic year")
    public ResponseEntity<ApiResponse<AcademicYearResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(academicYearService.get(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Create an academic year")
    public ResponseEntity<ApiResponse<AcademicYearResponse>> create(
            @Valid @RequestBody AcademicYearRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(academicYearService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Update an academic year")
    public ResponseEntity<ApiResponse<AcademicYearResponse>> update(
            @PathVariable Long id, @Valid @RequestBody AcademicYearRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(academicYearService.update(id, request)));
    }

    @PatchMapping("/{id}/current")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Mark or unmark this academic year as the current one")
    public ResponseEntity<ApiResponse<Void>> updateCurrent(
            @PathVariable Long id, @RequestParam boolean current) {
        academicYearService.updateCurrent(id, current);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Activate or deactivate an academic year")
    public ResponseEntity<ApiResponse<AcademicYearResponse>> updateStatus(
            @PathVariable Long id, @RequestParam boolean active) {
        return ResponseEntity.ok(ApiResponse.ok(academicYearService.updateStatus(id, active)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Delete an academic year")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        academicYearService.delete(id);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }
}
