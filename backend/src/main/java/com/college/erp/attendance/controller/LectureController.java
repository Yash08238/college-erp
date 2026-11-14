package com.college.erp.attendance.controller;

import com.college.erp.attendance.dto.LectureAttendanceResponse;
import com.college.erp.attendance.dto.LectureRequest;
import com.college.erp.attendance.dto.LectureResponse;
import com.college.erp.attendance.dto.MarkAttendanceRequest;
import com.college.erp.attendance.service.AttendanceService;
import com.college.erp.attendance.service.LectureService;
import com.college.erp.common.api.ApiResponse;
import com.college.erp.common.api.PageResponse;
import com.college.erp.security.AppUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Lecture sessions and their attendance sheet. */
@RestController
@RequestMapping("/api/v1/lectures")
@Tag(name = "Lectures")
public class LectureController {

    private final LectureService lectureService;
    private final AttendanceService attendanceService;

    public LectureController(LectureService lectureService, AttendanceService attendanceService) {
        this.lectureService = lectureService;
        this.attendanceService = attendanceService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List lecture sessions with pagination and filters")
    public ResponseEntity<ApiResponse<PageResponse<LectureResponse>>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String search,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long sectionId,
            @RequestParam(required = false) Long subjectId,
            @RequestParam(required = false) Long facultyUserId,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(lectureService.list(
                page, size, sort, search, from, to, sectionId, subjectId, facultyUserId, principal)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get one lecture session")
    public ResponseEntity<ApiResponse<LectureResponse>> get(
            @PathVariable Long id, @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(lectureService.get(id, principal)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'TIMETABLE_COORDINATOR')")
    @Operation(summary = "Schedule a lecture for an existing faculty allocation")
    public ResponseEntity<ApiResponse<LectureResponse>> create(
            @Valid @RequestBody LectureRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(lectureService.create(request, principal.getId())));
    }

    @GetMapping("/{id}/attendance")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Attendance roster of a lecture, empty before it is marked")
    public ResponseEntity<ApiResponse<LectureAttendanceResponse>> roster(
            @PathVariable Long id, @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(attendanceService.roster(id, principal)));
    }

    @PutMapping("/{id}/attendance")
    @PreAuthorize("hasRole('FACULTY')")
    @Operation(summary = "Mark the complete roster of a lecture once")
    public ResponseEntity<ApiResponse<LectureAttendanceResponse>> mark(
            @PathVariable Long id,
            @Valid @RequestBody MarkAttendanceRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(attendanceService.mark(id, request, principal)));
    }
}
