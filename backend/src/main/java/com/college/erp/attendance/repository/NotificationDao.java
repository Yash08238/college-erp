package com.college.erp.attendance.repository;

import com.college.erp.admission.domain.Notification;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Native notification writes that JPA cannot express: the low-attendance flag must be idempotent
 * even when two corrections race, and a caught unique-violation would poison the transaction.
 * {@code ON CONFLICT DO NOTHING} makes the insert a no-op instead.
 */
public interface NotificationDao extends Repository<Notification, Long> {

    @Modifying
    @Query(value = """
            insert into notifications (user_id, title, message, dedupe_key, created_at, updated_at)
            values (:userId, :title, :message, :dedupeKey, now(), now())
            on conflict do nothing
            """, nativeQuery = true)
    int insertLowAttendanceFlag(
            @Param("userId") Long userId,
            @Param("title") String title,
            @Param("message") String message,
            @Param("dedupeKey") String dedupeKey);
}
