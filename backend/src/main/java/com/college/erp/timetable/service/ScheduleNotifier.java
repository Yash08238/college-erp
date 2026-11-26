package com.college.erp.timetable.service;

import com.college.erp.academic.domain.Section;
import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.EnrollmentStatus;
import com.college.erp.admission.domain.Notification;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.repository.NotificationRepository;
import com.college.erp.security.domain.UserAccount;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes the in-app notifications produced by timetable changes.
 *
 * <p>Runs in the caller's transaction: a publish that rolls back must not leave students holding a
 * message about a schedule that does not exist. Titles and bodies are clipped to the column widths
 * so a long free-text reason can never turn a schedule change into a 500.
 */
@Component
public class ScheduleNotifier {

    private static final int TITLE_LIMIT = 120;
    private static final int MESSAGE_LIMIT = 500;

    private final EnrollmentRepository enrollmentRepository;
    private final NotificationRepository notificationRepository;

    public ScheduleNotifier(
            EnrollmentRepository enrollmentRepository,
            NotificationRepository notificationRepository) {
        this.enrollmentRepository = enrollmentRepository;
        this.notificationRepository = notificationRepository;
    }

    /** One message per actively enrolled student of the section. Returns the number written. */
    @Transactional(propagation = Propagation.MANDATORY)
    public int notifySectionStudents(Section section, String title, String message) {
        List<Enrollment> enrollments = enrollmentRepository.findWithStudentsBySectionAndStatus(
                section.getId(), EnrollmentStatus.ACTIVE);
        List<Notification> notifications = new ArrayList<>(enrollments.size());
        for (Enrollment enrollment : enrollments) {
            notifications.add(build(enrollment.getStudent().getUser(), title, message));
        }
        if (!notifications.isEmpty()) {
            notificationRepository.saveAll(notifications);
        }
        return notifications.size();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void notify(UserAccount user, String title, String message) {
        notificationRepository.save(build(user, title, message));
    }

    private static Notification build(UserAccount user, String title, String message) {
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setTitle(clip(title, TITLE_LIMIT));
        notification.setMessage(clip(message, MESSAGE_LIMIT));
        return notification;
    }

    private static String clip(String value, int limit) {
        String trimmed = value == null ? "" : value.trim();
        return trimmed.length() <= limit ? trimmed : trimmed.substring(0, limit - 3) + "...";
    }
}
