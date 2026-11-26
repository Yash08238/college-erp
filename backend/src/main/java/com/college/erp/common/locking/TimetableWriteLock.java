package com.college.erp.common.locking;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Coarse transaction-scoped lock for schedule writes.
 *
 * <p>Every conflict rule in the timetable is a read-then-write: "nobody else occupies this slot" is
 * checked and then the row is inserted. Two concurrent requests can both pass that read, so the
 * write path takes {@code pg_advisory_xact_lock} first. The lock is released when the transaction
 * ends, so a failure cannot strand it.
 *
 * <p>The key is deliberately coarse: timetable edits are human-paced, and one lock costs far less
 * than a per-teacher/per-room lock table would. The unique constraints on the tables remain as a
 * backstop if this lock is ever removed.
 */
@Component
public class TimetableWriteLock {

    private static final String ACQUIRE_SQL =
            "select pg_advisory_xact_lock(hashtext('timetable-write'))";

    private final EntityManager entityManager;

    public TimetableWriteLock(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * Blocks until the lock is held. Mandatory propagation: taking it outside a transaction would
     * release it immediately and protect nothing.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void acquire() {
        entityManager.createNativeQuery(ACQUIRE_SQL).getSingleResult();
    }
}
