package com.college.erp.transfer.domain;

import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Section;
import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.Student;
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
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A student's request to move to another section.
 *
 * <p>The target course and academic year are not stored here: they are read from
 * {@code toSection.batch}, so the three values can never drift apart. The request row is the
 * record of <em>why</em> an enrollment was closed; the enrollment itself only keeps a status
 * and an end date.
 */
@Entity
@Table(name = "transfer_requests")
@Getter
@Setter
@NoArgsConstructor
public class TransferRequest extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "from_enrollment_id", nullable = false)
    private Enrollment fromEnrollment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "to_batch_id", nullable = false)
    private Batch toBatch;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "to_section_id", nullable = false)
    private Section toSection;

    @Column(name = "reason", nullable = false, length = 400)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private TransferStatus status = TransferStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by")
    private UserAccount decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decision_reason", length = 400)
    private String decisionReason;

    /** The enrollment created by an approval; null while pending and after a rejection. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resulting_enrollment_id")
    private Enrollment resultingEnrollment;

    /**
     * Reference returned by the invoice issuer at approval. The fee module does not exist yet,
     * so Phase 7 backfills real invoices from this column.
     */
    @Column(name = "invoice_stub_ref", length = 64)
    private String invoiceStubRef;
}
