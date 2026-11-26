package com.college.erp.timetable.controller;

import com.college.erp.common.api.ApiResponse;
import com.college.erp.common.api.PageResponse;
import com.college.erp.security.AppUserDetails;
import com.college.erp.timetable.dto.MyTimetableResponse;
import com.college.erp.timetable.dto.PublishResultResponse;
import com.college.erp.timetable.dto.TimetableDetailResponse;
import com.college.erp.timetable.dto.TimetableRequest;
import com.college.erp.timetable.dto.TimetableResponse;
import com.college.erp.timetable.dto.TimetableSlotRequest;
import com.college.erp.timetable.dto.TimetableSlotResponse;
import com.college.erp.timetable.service.TimetablePublishService;
import com.college.erp.timetable.service.TimetableService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Weekly timetables: the coordinator builds and publishes, everyone else reads their own week.
 * Authorisation is per method because the two audiences share one resource.
 */
@RestController
@RequestMapping("/api/v1/timetables")
@Tag(name = "Timetables")
public class TimetableController {

    private final TimetableService timetableService;
    private final TimetablePublishService timetablePublishService;

    public TimetableController(
            TimetableService timetableService, TimetablePublishService timetablePublishService) {
        this.timetableService = timetableService;
        this.timetablePublishService = timetablePublishService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'TIMETABLE_COORDINATOR')")
    @Operation(summary = "List timetables with pagination, search, status and section filter")
    public ResponseEntity<ApiResponse<PageResponse<TimetableResponse>>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long sectionId) {
        return ResponseEntity.ok(ApiResponse.ok(
                timetableService.list(page, size, sort, search, status, sectionId)));
    }

    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('FACULTY', 'STUDENT')")
    @Operation(summary = "Weekly view of the signed-in faculty member or student")
    public ResponseEntity<ApiResponse<MyTimetableResponse>> mine(
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(timetableService.readMine(principal)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get one timetable, scoped to the caller's own slots or section")
    public ResponseEntity<ApiResponse<TimetableDetailResponse>> get(
            @PathVariable Long id, @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(timetableService.get(id, principal)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'TIMETABLE_COORDINATOR')")
    @Operation(summary = "Create the draft timetable of a section")
    public ResponseEntity<ApiResponse<TimetableResponse>> create(
            @Valid @RequestBody TimetableRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(timetableService.create(request, principal.getId())));
    }

    @PostMapping("/{id}/slots")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'TIMETABLE_COORDINATOR')")
    @Operation(summary = "Add a weekly slot to a draft timetable")
    public ResponseEntity<ApiResponse<TimetableSlotResponse>> addSlot(
            @PathVariable Long id,
            @Valid @RequestBody TimetableSlotRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(timetableService.addSlot(id, request, principal.getId())));
    }

    @PutMapping("/{id}/slots/{slotId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'TIMETABLE_COORDINATOR')")
    @Operation(summary = "Move a weekly slot to another teacher, day, time or room")
    public ResponseEntity<ApiResponse<TimetableSlotResponse>> updateSlot(
            @PathVariable Long id,
            @PathVariable Long slotId,
            @Valid @RequestBody TimetableSlotRequest request,
            @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                timetableService.updateSlot(id, slotId, request, principal.getId())));
    }

    @DeleteMapping("/{id}/slots/{slotId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'TIMETABLE_COORDINATOR')")
    @Operation(summary = "Remove a weekly slot from a draft timetable")
    public ResponseEntity<ApiResponse<Void>> removeSlot(
            @PathVariable Long id,
            @PathVariable Long slotId,
            @AuthenticationPrincipal AppUserDetails principal) {
        timetableService.removeSlot(id, slotId, principal.getId());
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'TIMETABLE_COORDINATOR')")
    @Operation(summary = "Publish a timetable and generate its lecture sessions")
    public ResponseEntity<ApiResponse<PublishResultResponse>> publish(
            @PathVariable Long id, @AuthenticationPrincipal AppUserDetails principal) {
        return ResponseEntity.ok(ApiResponse.ok(
                timetablePublishService.publish(id, principal.getId())));
    }
}
