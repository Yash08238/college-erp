package com.college.erp.academic.repository;

import com.college.erp.academic.domain.Subject;
import com.college.erp.academic.domain.SubjectPrerequisite;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SubjectPrerequisiteRepository
        extends JpaRepository<SubjectPrerequisite, Long>, JpaSpecificationExecutor<SubjectPrerequisite> {

    boolean existsBySubjectId(Long subjectId);

    boolean existsByPrerequisiteSubjectId(Long prerequisiteSubjectId);

    boolean existsBySubjectIdAndPrerequisiteSubjectId(Long subjectId, Long prerequisiteSubjectId);

    /**
     * Every subject a course's active subjects require as a prerequisite. Course-scoped rather
     * than transaction-scoped because a transfer is decided per course, not per subject.
     */
    @Query("select distinct sp.prerequisiteSubject from SubjectPrerequisite sp "
            + "where sp.subject.id in "
            + "(select s.id from Subject s where s.course.id = :courseId and s.active = true)")
    List<Subject> findPrerequisiteSubjectsForCourse(@Param("courseId") Long courseId);
}
