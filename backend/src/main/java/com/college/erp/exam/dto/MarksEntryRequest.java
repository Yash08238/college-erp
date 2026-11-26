package com.college.erp.exam.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/** Whole-section marks entry: every actively enrolled student exactly once. */
public record MarksEntryRequest(@NotEmpty @Valid List<MarkItemRequest> results) {
}
