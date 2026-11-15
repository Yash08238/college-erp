package com.college.erp.transfer.controller;

import com.college.erp.common.api.ApiResponse;
import com.college.erp.common.api.PageResponse;
import com.college.erp.security.AppUserDetails;
import com.college.erp.transfer.dto.TransferRejectRequest;
import com.college.erp.transfer.dto.TransferRequestInput;
import com.college.erp.transfer.dto.TransferResponse;
import com.college.erp.transfer.service.TransferDecisionService;
import com.college.erp.transfer.service.TransferService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Course transfers: students raise and track their own requests, Super Admin decides them.
 * Authorisation is per method because the two audiences share one resource.
 */
@RestController
@RequestMapping("/api/v1/transfers")
@Tag(name = "Transfers")
public class TransferController {

    private final TransferService transferService;
    private final TransferDecisionService transferDecisionService;

    public TransferController(
            TransferService transferService, TransferDecisionService transferDecisionService) {
        this.transferService = transferService;
        this.transferDecisionService = transferDecisionService;
    }

    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Request a transfer to another section")
    public ResponseEntity<ApiResponse<TransferResponse>> submit(
            @Valid @RequestBody TransferRequestInput request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(transferService.submit(request, principal.getId())));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "List the signed-in student's transfer requests")
    public ResponseEntity<ApiResponse<PageResponse<TransferResponse>>> listMine(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                transferService.listMine(page, size, principal.getId())));
    }

    @GetMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "List transfer requests with pagination, search and status filter")
    public ResponseEntity<ApiResponse<PageResponse<TransferResponse>>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(ApiResponse.ok(
                transferService.listQueue(page, size, sort, search, status)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'STUDENT')")
    @Operation(summary = "Get one transfer request, scoped to its owner unless Super Admin")
    public ResponseEntity<ApiResponse<TransferResponse>> get(
            @PathVariable Long id,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                transferService.get(id, principal.getId(), principal.getRoleCode())));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Approve a pending transfer request")
    public ResponseEntity<ApiResponse<TransferResponse>> approve(
            @PathVariable Long id,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                transferDecisionService.approve(id, principal.getId())));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Reject a pending transfer request with a reason")
    public ResponseEntity<ApiResponse<TransferResponse>> reject(
            @PathVariable Long id,
            @Valid @RequestBody TransferRejectRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                transferDecisionService.reject(id, request.reason(), principal.getId())));
    }
}
