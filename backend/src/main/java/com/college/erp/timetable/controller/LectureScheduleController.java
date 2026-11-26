package com.college.erp.timetable.controller;

import com.college.erp.attendance.dto.LectureResponse;
import com.college.erp.common.api.ApiResponse;
import com.college.erp.security.AppUserDetails;
import com.college.erp.timetable.dto.LectureCancelRequest;
import com.college.erp.timetable.dto.LectureChangeResponse;
import com.college.erp.timetable.dto.LectureRescheduleRequest;
import com.college.erp.timetable.service.LectureChangeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Changes to an already scheduled lecture.
 *
 * <p>Lives in the timetable module rather than next to {@code LectureController}: cancelling and
 * rescheduling are timetable operations, and putting them here keeps the attendance module free of
 * any dependency on timetables. The URL stays under the lecture resource it changes.
 */
@RestController
@RequestMapping("/api/v1/lectures")
@Tag(name = "Lectures")
public class LectureScheduleController {

    private final LectureChangeService lectureChangeService;

    public LectureScheduleController(LectureChangeService lectureChangeService) {
        this.lectureChangeService = lectureChangeService;
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'TIMETABLE_COORDINATOR')")
    @Operation(summary = "Cancel one lecture with a reason; refused once attendance is marked")
    public ResponseEntity<ApiResponse<LectureResponse>> cancel(
            @PathVariable Long id,
            @Valid @RequestBody LectureCancelRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                lectureChangeService.cancel(id, request.reason(), principal.getId())));
    }

    @PostMapping("/{id}/reschedule")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'TIMETABLE_COORDINATOR')")
    @Operation(summary = "Move one lecture, re-checking teacher, room and section conflicts")
    public ResponseEntity<ApiResponse<LectureResponse>> reschedule(
            @PathVariable Long id,
            @Valid @RequestBody LectureRescheduleRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                lectureChangeService.reschedule(id, request, principal.getId())));
    }

    @GetMapping("/{id}/changes")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Change history of one lecture, readable by whoever may read the lecture")
    public ResponseEntity<ApiResponse<List<LectureChangeResponse>>> changes(
            @PathVariable Long id, @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                lectureChangeService.history(id, principal)));
    }
}
