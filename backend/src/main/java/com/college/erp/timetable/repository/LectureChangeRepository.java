package com.college.erp.timetable.repository;

import com.college.erp.timetable.domain.LectureChange;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LectureChangeRepository extends JpaRepository<LectureChange, Long> {

    /** Newest first; the actor name is shown next to the reason, so it is fetched with the row. */
    @EntityGraph(attributePaths = {"actor"})
    List<LectureChange> findByLectureSessionIdOrderByCreatedAtDesc(Long lectureSessionId);
}
