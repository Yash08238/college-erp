package com.college.erp.exam.service;

import com.college.erp.admission.domain.Notification;
import com.college.erp.admission.domain.Student;
import com.college.erp.admission.repository.NotificationRepository;
import com.college.erp.exam.domain.Exam;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes the in-app notifications produced by results.
 *
 * <p>Runs in the caller's transaction: a publication that rolls back must not leave students
 * holding a message about results they cannot see. Titles and bodies are clipped to the column
 * widths so a long free-text reason can never turn a correction into a 500.
 */
@Component
public class ResultNotifier {

    private static final int TITLE_LIMIT = 120;
    private static final int MESSAGE_LIMIT = 500;

    private final NotificationRepository notificationRepository;

    public ResultNotifier(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    /** One message per student that has a result; returns how many were written. */
    @Transactional(propagation = Propagation.MANDATORY)
    public int resultsPublished(Exam exam, List<Student> students) {
        List<Notification> notifications = new ArrayList<>();
        for (Student student : students) {
            Notification notification = new Notification();
            notification.setUser(student.getUser());
            notification.setTitle(clip(
                    "Results published: " + exam.getSubject().getCode(), TITLE_LIMIT));
            notification.setMessage(clip(
                    "Your marks for " + exam.getName() + " (" + exam.getSubject().getName()
                            + ") in section " + exam.getSection().getName()
                            + " are now available on your results page.", MESSAGE_LIMIT));
            notifications.add(notification);
        }
        notificationRepository.saveAll(notifications);
        return notifications.size();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void resultCorrected(
            Exam exam,
            Student student,
            BigDecimal previousMarks,
            BigDecimal newMarks,
            boolean absent,
            String reason) {
        Notification notification = new Notification();
        notification.setUser(student.getUser());
        notification.setTitle(clip(
                "Result updated: " + exam.getSubject().getCode(), TITLE_LIMIT));
        notification.setMessage(clip(
                "Your marks for " + exam.getName() + " were changed from "
                        + describe(previousMarks) + " to " + describe(newMarks)
                        + (absent ? " (absent)" : "") + ". Reason: " + reason, MESSAGE_LIMIT));
        notificationRepository.save(notification);
    }

    private static String describe(BigDecimal marks) {
        return marks == null ? "absent" : marks.toPlainString();
    }

    private static String clip(String value, int limit) {
        String trimmed = value == null ? "" : value.trim();
        return trimmed.length() <= limit ? trimmed : trimmed.substring(0, limit);
    }
}
