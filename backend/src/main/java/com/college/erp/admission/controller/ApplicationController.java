package com.college.erp.admission.controller;

import com.college.erp.admission.dto.ApplicationRequest;
import com.college.erp.admission.dto.ApplicationResponse;
import com.college.erp.admission.service.ApplicationService;
import com.college.erp.common.api.ApiResponse;
import com.college.erp.common.api.PageResponse;
import com.college.erp.security.AppUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admission application intake and screening. Officers (and Super Admin) only. */
@RestController
@RequestMapping("/api/v1/admissions")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMISSION_OFFICER')")
@Tag(name = "Admissions")
public class ApplicationController {

    private final ApplicationService applicationService;

    public ApplicationController(ApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @GetMapping
    @Operation(summary = "List applications with pagination, search and filters")
    public ResponseEntity<ApiResponse<PageResponse<ApplicationResponse>>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long programId,
            @RequestParam(required = false) Long academicYearId) {
        return ResponseEntity.ok(ApiResponse.ok(
                applicationService.list(page, size, sort, search, status, programId, academicYearId)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one application")
    public ResponseEntity<ApiResponse<ApplicationResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(applicationService.get(id)));
    }

    @PostMapping
    @Operation(summary = "Submit a new application")
    public ResponseEntity<ApiResponse<ApplicationResponse>> create(
            @Valid @RequestBody ApplicationRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(applicationService.create(request, principal.getId())));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Edit an application that has not been decided yet")
    public ResponseEntity<ApiResponse<ApplicationResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody ApplicationRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(applicationService.update(id, request, principal.getId())));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Move an application to UNDER_REVIEW")
    public ResponseEntity<ApiResponse<ApplicationResponse>> markUnderReview(
            @PathVariable Long id,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(applicationService.markUnderReview(id, principal.getId())));
    }
}
