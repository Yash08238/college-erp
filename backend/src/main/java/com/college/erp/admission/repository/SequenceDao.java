package com.college.erp.admission.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

/**
 * DB-backed sequences. Generated identifiers come from PostgreSQL so that two concurrent
 * approvals can never collide on an application or enrollment number.
 */
@Repository
public class SequenceDao {

    @PersistenceContext
    private EntityManager entityManager;

    public long nextVal(String sequenceName) {
        Long value = (Long) entityManager
                .createNativeQuery("SELECT nextval(:name)", Long.class)
                .setParameter("name", sequenceName)
                .getSingleResult();
        if (value == null) {
            throw new IllegalStateException("Sequence '" + sequenceName + "' returned no value");
        }
        return value;
    }
}
