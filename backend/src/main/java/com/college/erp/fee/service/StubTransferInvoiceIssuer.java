package com.college.erp.fee.service;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Course;
import com.college.erp.admission.domain.Student;
import com.college.erp.fee.port.TransferInvoiceIssuer;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Phase 4 implementation of {@link TransferInvoiceIssuer}: records that an invoice is owed for
 * the new course without inventing a fee schema.
 *
 * <p>The reference is stored on the transfer request and audited, which is what Phase 7 needs
 * in order to raise the real invoice later.
 */
@Service
public class StubTransferInvoiceIssuer implements TransferInvoiceIssuer {

    /** Prefix Phase 7 uses to find transfers that still need a real invoice. */
    public static final String REFERENCE_PREFIX = "TSTUB-";

    @Override
    public String issueTransferInvoice(Student student, Course targetCourse, AcademicYear academicYear) {
        return REFERENCE_PREFIX + UUID.randomUUID();
    }
}
