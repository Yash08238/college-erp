package com.college.erp.exam.controller;

import com.college.erp.common.api.ApiResponse;
import com.college.erp.common.api.PageResponse;
import com.college.erp.exam.dto.ExamCorrectionResponse;
import com.college.erp.exam.dto.ExamDetailResponse;
import com.college.erp.exam.dto.ExamRequest;
import com.college.erp.exam.dto.ExamResponse;
import com.college.erp.exam.dto.ExamResultCorrectionRequest;
import com.college.erp.exam.dto.ExamRosterEntryResponse;
import com.college.erp.exam.dto.MarksEntryRequest;
import com.college.erp.exam.dto.PublishExamResponse;
import com.college.erp.exam.service.ExamPublishService;
import com.college.erp.exam.service.ExamResultService;
import com.college.erp.exam.service.ExamService;
import com.college.erp.security.AppUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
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

/** Exam setup, marks entry, corrections and publication. */
@RestController
@RequestMapping("/api/v1/exams")
@Tag(name = "Exams")
public class ExamController {

    private final ExamService examService;
    private final ExamResultService examResultService;
    private final ExamPublishService examPublishService;

    public ExamController(
            ExamService examService,
            ExamResultService examResultService,
            ExamPublishService examPublishService) {
        this.examService = examService;
        this.examResultService = examResultService;
        this.examPublishService = examPublishService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FACULTY')")
    @Operation(summary = "List exams with pagination and filters")
    public ResponseEntity<ApiResponse<PageResponse<ExamResponse>>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long sectionId,
            @RequestParam(required = false) Boolean published,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(examService.list(
                page, size, sort, search, subjectId, sectionId, published, principal)));
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Create an exam for a subject and section")
    public ResponseEntity<ApiResponse<ExamResponse>> create(
            @Valid @RequestBody ExamRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(examService.create(request, principal.getId())));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FACULTY')")
    @Operation(summary = "Exam with the section's marks sheet, blank before entry")
    public ResponseEntity<ApiResponse<ExamDetailResponse>> detail(
            @PathVariable Long id, @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(examResultService.detail(id, principal)));
    }

    @PutMapping("/{id}/results")
    @PreAuthorize("hasRole('FACULTY')")
    @Operation(summary = "Enter the complete marks sheet of an exam once")
    public ResponseEntity<ApiResponse<ExamDetailResponse>> enterMarks(
            @PathVariable Long id,
            @Valid @RequestBody MarksEntryRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(examResultService.enter(id, request, principal)));
    }

    @PatchMapping("/{id}/results/{resultId}")
    @PreAuthorize("hasRole('FACULTY')")
    @Operation(summary = "Correct one result with a mandatory reason")
    public ResponseEntity<ApiResponse<ExamRosterEntryResponse>> correct(
            @PathVariable Long id,
            @PathVariable Long resultId,
            @Valid @RequestBody ExamResultCorrectionRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                examResultService.correct(id, resultId, request, principal)));
    }

    @GetMapping("/{id}/corrections")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FACULTY')")
    @Operation(summary = "Correction history of an exam, newest first")
    public ResponseEntity<ApiResponse<List<ExamCorrectionResponse>>> corrections(
            @PathVariable Long id, @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(examResultService.corrections(id, principal)));
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Publish the results of an exam to its students")
    public ResponseEntity<ApiResponse<PublishExamResponse>> publish(
            @PathVariable Long id, @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(examPublishService.publish(id, principal)));
    }
}
