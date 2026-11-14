package com.college.erp.attendance.controller;

import com.college.erp.attendance.dto.AttendanceCorrectionRequest;
import com.college.erp.attendance.dto.AttendanceRecordResponse;
import com.college.erp.attendance.dto.AttendanceSummaryResponse;
import com.college.erp.attendance.dto.SessionAttendanceResponse;
import com.college.erp.attendance.service.AttendanceService;
import com.college.erp.attendance.service.AttendanceSummaryService;
import com.college.erp.common.api.ApiResponse;
import com.college.erp.common.api.PageResponse;
import com.college.erp.security.AppUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Attendance corrections and the student's own attendance. */
@RestController
@RequestMapping("/api/v1/attendance")
@Tag(name = "Attendance")
public class AttendanceController {

    private final AttendanceService attendanceService;
    private final AttendanceSummaryService attendanceSummaryService;

    public AttendanceController(
            AttendanceService attendanceService,
            AttendanceSummaryService attendanceSummaryService) {
        this.attendanceService = attendanceService;
        this.attendanceSummaryService = attendanceSummaryService;
    }

    @PatchMapping("/{recordId}")
    @PreAuthorize("hasRole('FACULTY')")
    @Operation(summary = "Correct one attendance record with a mandatory reason")
    public ResponseEntity<ApiResponse<AttendanceRecordResponse>> correct(
            @PathVariable Long recordId,
            @Valid @RequestBody AttendanceCorrectionRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                attendanceService.correct(recordId, request, principal)));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Overall and subject-wise attendance of the signed-in student")
    public ResponseEntity<ApiResponse<AttendanceSummaryResponse>> myAttendance(
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                attendanceSummaryService.currentStudent(principal)));
    }

    @GetMapping("/me/sessions")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Recorded session history of the signed-in student")
    public ResponseEntity<ApiResponse<PageResponse<SessionAttendanceResponse>>> mySessions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                attendanceSummaryService.currentStudentSessions(principal, page, size)));
    }
}
