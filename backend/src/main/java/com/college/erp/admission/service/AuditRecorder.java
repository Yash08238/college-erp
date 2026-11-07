package com.college.erp.admission.service;

import com.college.erp.admission.domain.AuditEntry;
import com.college.erp.admission.repository.AuditEntryRepository;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Shared writer for the audit trail; runs in the caller's transaction. */
@Service
public class AuditRecorder {

    private final AuditEntryRepository auditEntryRepository;
    private final UserAccountRepository userAccountRepository;

    public AuditRecorder(AuditEntryRepository auditEntryRepository, UserAccountRepository userAccountRepository) {
        this.auditEntryRepository = auditEntryRepository;
        this.userAccountRepository = userAccountRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(
            Long actorId, String action, String entityType, Long entityId, String details) {
        UserAccount actor = userAccountRepository.findById(actorId)
                .orElseThrow(() -> new IllegalStateException(
                        "Audit actor " + actorId + " not found for action '" + action + "'"));
        AuditEntry entry = new AuditEntry();
        entry.setActor(actor);
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setDetails(details);
        auditEntryRepository.save(entry);
    }
}
