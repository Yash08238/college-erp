package com.college.erp.academic.controller;

import com.college.erp.academic.dto.FacultySubjectAssignmentRequest;
import com.college.erp.academic.dto.FacultySubjectAssignmentResponse;
import com.college.erp.academic.service.FacultySubjectAssignmentService;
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
@RequestMapping("/api/v1/faculty-assignments")
@Tag(name = "Faculty assignments")
public class FacultySubjectAssignmentController {

    private final FacultySubjectAssignmentService facultySubjectAssignmentService;

    public FacultySubjectAssignmentController(
            FacultySubjectAssignmentService facultySubjectAssignmentService) {
        this.facultySubjectAssignmentService = facultySubjectAssignmentService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List faculty allocations with pagination, search and filters")
    public ResponseEntity<ApiResponse<PageResponse<FacultySubjectAssignmentResponse>>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long facultyUserId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long academicYearId,
            @RequestParam(required = false) Long sectionId,
            @RequestParam(required = false) Boolean active) {
        return ResponseEntity.ok(ApiResponse.ok(facultySubjectAssignmentService.list(
                page, size, sort, search, facultyUserId, subjectId, academicYearId, sectionId, active)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get one faculty allocation")
    public ResponseEntity<ApiResponse<FacultySubjectAssignmentResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(facultySubjectAssignmentService.get(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Allocate a faculty account to a subject, section and academic year")
    public ResponseEntity<ApiResponse<FacultySubjectAssignmentResponse>> create(
            @Valid @RequestBody FacultySubjectAssignmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(facultySubjectAssignmentService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Update a faculty allocation")
    public ResponseEntity<ApiResponse<FacultySubjectAssignmentResponse>> update(
            @PathVariable Long id, @Valid @RequestBody FacultySubjectAssignmentRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(facultySubjectAssignmentService.update(id, request)));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Activate or deactivate a faculty allocation")
    public ResponseEntity<ApiResponse<FacultySubjectAssignmentResponse>> updateStatus(
            @PathVariable Long id, @RequestParam boolean active) {
        return ResponseEntity.ok(ApiResponse.ok(facultySubjectAssignmentService.updateStatus(id, active)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Delete a faculty allocation")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        facultySubjectAssignmentService.delete(id);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }
}
