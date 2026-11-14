package com.college.erp.attendance.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Complete marking of one lecture. The service refuses partial payloads: every active student of
 * the section must appear exactly once, so a forgotten row can never read as an absence.
 *
 * <p>The size cap guards the request body, not the domain: a section holds at most its seat limit,
 * and realistic sections stay far below 1000 students. The roster endpoint reports the real count.
 */
public record MarkAttendanceRequest(
        @NotEmpty @Size(max = 1000) List<@Valid MarkItemRequest> records) {
}
