package com.college.erp.academic.dto;

import com.college.erp.academic.domain.Section;
import java.time.Instant;

public record SectionResponse(
        Long id,
        Long batchId,
        String batchName,
        String name,
        int seatLimit,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static SectionResponse from(Section section) {
        return new SectionResponse(
                section.getId(),
                section.getBatch().getId(),
                section.getBatch().getName(),
                section.getName(),
                section.getSeatLimit(),
                section.isActive(),
                section.getCreatedAt(),
                section.getUpdatedAt());
    }
}
