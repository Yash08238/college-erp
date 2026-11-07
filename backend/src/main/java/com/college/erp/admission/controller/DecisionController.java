package com.college.erp.admission.controller;

import com.college.erp.admission.dto.ApprovalResponse;
import com.college.erp.admission.dto.RejectRequest;
import com.college.erp.admission.service.DecisionService;
import com.college.erp.common.api.ApiResponse;
import com.college.erp.security.AppUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Approve or reject an application. Approval creates student ID, profile, login,
 * enrollment, audit and notification rows in one transaction; the temporary password
 * is returned exactly once here and never stored in plaintext.
 */
@RestController
@RequestMapping("/api/v1/admissions")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMISSION_OFFICER')")
@Tag(name = "Admission decisions")
public class DecisionController {

    private final DecisionService decisionService;

    public DecisionController(DecisionService decisionService) {
        this.decisionService = decisionService;
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "Approve an application and create the student record atomically")
    public ResponseEntity<ApiResponse<ApprovalResponse>> approve(
            @PathVariable Long id,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(decisionService.approve(id, principal.getId())));
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Reject an application with a mandatory reason")
    public ResponseEntity<ApiResponse<Void>> reject(
            @PathVariable Long id,
            @Valid @RequestBody RejectRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        decisionService.reject(id, request.reason(), principal.getId());
        return ResponseEntity.ok(ApiResponse.ok(null));
    }
}
