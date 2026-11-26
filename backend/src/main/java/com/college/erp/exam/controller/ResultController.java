package com.college.erp.exam.controller;

import com.college.erp.common.api.ApiResponse;
import com.college.erp.exam.dto.MyResultsResponse;
import com.college.erp.exam.service.ResultService;
import com.college.erp.security.AppUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in student's own results. */
@RestController
@RequestMapping("/api/v1/results")
@Tag(name = "Results")
public class ResultController {

    private final ResultService resultService;

    public ResultController(ResultService resultService) {
        this.resultService = resultService;
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Report card of the signed-in student, published results only")
    public ResponseEntity<ApiResponse<MyResultsResponse>> mine(
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(resultService.myResults(principal)));
    }
}
