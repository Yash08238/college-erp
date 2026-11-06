package com.college.erp.academic.controller;

import com.college.erp.academic.dto.SubjectPrerequisiteRequest;
import com.college.erp.academic.dto.SubjectPrerequisiteResponse;
import com.college.erp.academic.service.SubjectPrerequisiteService;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Prerequisite links: list, create and delete only; there is no status or update endpoint. */
@RestController
@RequestMapping("/api/v1/subject-prerequisites")
@Tag(name = "Subject prerequisites")
public class SubjectPrerequisiteController {

    private final SubjectPrerequisiteService subjectPrerequisiteService;

    public SubjectPrerequisiteController(
            SubjectPrerequisiteService subjectPrerequisiteService) {
        this.subjectPrerequisiteService = subjectPrerequisiteService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List prerequisite links with pagination, search and subject filters")
    public ResponseEntity<ApiResponse<PageResponse<SubjectPrerequisiteResponse>>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long prerequisiteSubjectId) {
        return ResponseEntity.ok(ApiResponse.ok(subjectPrerequisiteService.list(
                page, size, sort, search, subjectId, prerequisiteSubjectId)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get one prerequisite link")
    public ResponseEntity<ApiResponse<SubjectPrerequisiteResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(subjectPrerequisiteService.get(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Create a prerequisite link")
    public ResponseEntity<ApiResponse<SubjectPrerequisiteResponse>> create(
            @Valid @RequestBody SubjectPrerequisiteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(subjectPrerequisiteService.create(request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Remove a prerequisite link")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        subjectPrerequisiteService.delete(id);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }
}
