package com.college.erp.fee.port;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Course;
import com.college.erp.admission.domain.Student;

/**
 * Issues the invoice the target course requires for a transferred student.
 *
 * <p>The fee module arrives in Phase 7. Until then the shipped implementation returns a
 * reference string that the transfer stores and audits, so nothing about the future fee
 * schema is guessed here. Phase 7 replaces the bean with a real writer and backfills every
 * transfer whose {@code invoice_stub_ref} starts with the stub prefix.
 */
public interface TransferInvoiceIssuer {

    /**
     * @return a non-blank reference that uniquely identifies the invoice to be raised
     */
    String issueTransferInvoice(Student student, Course targetCourse, AcademicYear academicYear);
}
