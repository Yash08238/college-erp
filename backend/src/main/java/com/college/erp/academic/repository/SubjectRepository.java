package com.college.erp.academic.repository;

import com.college.erp.academic.domain.Subject;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SubjectRepository
        extends JpaRepository<Subject, Long>, JpaSpecificationExecutor<Subject> {

    boolean existsByCourseId(Long courseId);

    boolean existsByCourseIdAndCodeIgnoreCase(Long courseId, String code);

    boolean existsByCourseIdAndCodeIgnoreCaseAndIdNot(Long courseId, String code, Long id);

    /** Identifiers only: the transfer prerequisite check never needs the subject rows. */
    @Query("select s.id from Subject s where s.course.id = :courseId and s.active = true")
    List<Long> findActiveIdsByCourseId(@Param("courseId") Long courseId);
}
