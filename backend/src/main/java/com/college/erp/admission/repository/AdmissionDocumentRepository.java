package com.college.erp.admission.repository;

import com.college.erp.admission.domain.AdmissionDocument;
import com.college.erp.admission.domain.DocumentType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdmissionDocumentRepository extends JpaRepository<AdmissionDocument, Long> {

    Optional<AdmissionDocument> findByApplicationIdAndDocumentType(
            Long applicationId, DocumentType documentType);

    List<AdmissionDocument> findByApplicationId(Long applicationId);

    boolean existsByApplicationIdAndDocumentType(Long applicationId, DocumentType documentType);
}
