package com.college.erp.admission.controller;

import com.college.erp.admission.dto.DocumentRequest;
import com.college.erp.admission.dto.DocumentResponse;
import com.college.erp.admission.dto.DocumentVerifyRequest;
import com.college.erp.admission.service.DocumentService;
import com.college.erp.common.api.ApiResponse;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Document checklist of an application; officers and Super Admin only. */
@RestController
@RequestMapping("/api/v1/admissions/{applicationId}/documents")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMISSION_OFFICER')")
@Tag(name = "Admission documents")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @GetMapping
    @Operation(summary = "List the document checklist of an application")
    public ResponseEntity<ApiResponse<List<DocumentResponse>>> list(
            @PathVariable Long applicationId) {
        return ResponseEntity.ok(ApiResponse.ok(documentService.list(applicationId)));
    }

    @PostMapping
    @Operation(summary = "Add a document to the checklist")
    public ResponseEntity<ApiResponse<DocumentResponse>> add(
            @PathVariable Long applicationId,
            @Valid @RequestBody DocumentRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.ok(documentService.add(applicationId, request, principal.getId())));
    }

    @PatchMapping("/{documentId}")
    @Operation(summary = "Verify or unverify a checklist item")
    public ResponseEntity<ApiResponse<DocumentResponse>> verify(
            @PathVariable Long applicationId,
            @PathVariable Long documentId,
            @Valid @RequestBody DocumentVerifyRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                documentService.verify(applicationId, documentId, request, principal.getId())));
    }
}
