package com.college.erp.exam.domain;

import com.college.erp.common.domain.BaseEntity;
import com.college.erp.security.domain.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Immutable history row for a marks change: who changed what, from which value, to which value and
 * why. Rows are only ever inserted; nothing in the platform edits or deletes them.
 */
@Entity
@Table(name = "exam_result_corrections")
@Getter
@Setter
@NoArgsConstructor
public class ExamResultCorrection extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exam_result_id", nullable = false)
    private ExamResult examResult;

    @Column(name = "previous_marks", precision = 6, scale = 2)
    private BigDecimal previousMarks;

    @Column(name = "new_marks", precision = 6, scale = 2)
    private BigDecimal newMarks;

    @Column(name = "previous_absent", nullable = false)
    private boolean previousAbsent;

    @Column(name = "new_absent", nullable = false)
    private boolean newAbsent;

    @Column(name = "previous_grade", nullable = false, length = 8)
    private String previousGrade;

    @Column(name = "new_grade", nullable = false, length = 8)
    private String newGrade;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", nullable = false, length = 16)
    private ExamResultStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 16)
    private ExamResultStatus newStatus;

    @Column(name = "reason", nullable = false, length = 400)
    private String reason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "corrected_by", nullable = false)
    private UserAccount correctedBy;

    @Column(name = "corrected_at", nullable = false)
    private Instant correctedAt;
}
