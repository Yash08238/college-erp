package com.college.erp.transfer;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Program;
import com.college.erp.academic.domain.Subject;
import com.college.erp.academic.repository.SubjectPrerequisiteRepository;
import com.college.erp.academic.repository.SubjectRepository;
import com.college.erp.admission.domain.Student;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.transfer.service.CourseCoveragePrerequisitePolicy;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Course-coverage prerequisite gate: the only claim the system can verify before marks exist. */
@ExtendWith(MockitoExtension.class)
class CourseCoveragePrerequisitePolicyTest {

    @Mock
    private SubjectRepository subjectRepository;
    @Mock
    private SubjectPrerequisiteRepository prerequisiteRepository;

    private CourseCoveragePrerequisitePolicy policy;

    @BeforeEach
    void setUp() {
        policy = new CourseCoveragePrerequisitePolicy(subjectRepository, prerequisiteRepository);
    }

    @Test
    void aTargetCourseWithoutPrerequisitesAlwaysPasses() {
        when(prerequisiteRepository.findPrerequisiteSubjectsForCourse(2L)).thenReturn(List.of());

        assertThatCode(() -> policy.verify(student(), currentCourse(), targetCourse()))
                .doesNotThrowAnyException();
        verifyNoInteractions(subjectRepository);
    }

    @Test
    void aPrerequisiteOfferedByTheCurrentCoursePasses() {
        when(prerequisiteRepository.findPrerequisiteSubjectsForCourse(2L))
                .thenReturn(List.of(subject(10L, "CS101")));
        when(subjectRepository.findActiveIdsByCourseId(1L)).thenReturn(List.of(10L, 11L));

        assertThatCode(() -> policy.verify(student(), currentCourse(), targetCourse()))
                .doesNotThrowAnyException();
    }

    @Test
    void aPrerequisiteOwnedByAnotherCourseIsRefusedWithItsCode() {
        when(prerequisiteRepository.findPrerequisiteSubjectsForCourse(2L))
                .thenReturn(List.of(subject(10L, "CS101"), subject(30L, "MA201")));
        when(subjectRepository.findActiveIdsByCourseId(1L)).thenReturn(List.of(10L, 11L));

        assertThatThrownBy(() -> policy.verify(student(), currentCourse(), targetCourse()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("MA201")
                .hasMessageContaining("B.Sc Data Science")
                .hasMessageContaining("B.Sc Computer Science");
    }

    private Student student() {
        Student student = new Student();
        student.setId(1L);
        student.setEnrollmentNumber("STU-2026-000001");
        return student;
    }

    private Course currentCourse() {
        return course(1L, "BSC", "B.Sc Computer Science");
    }

    private Course targetCourse() {
        return course(2L, "BSD", "B.Sc Data Science");
    }

    private Course course(Long id, String code, String name) {
        Program program = new Program();
        program.setId(1L);
        program.setCode("P1");
        program.setName("Program");
        Course course = new Course();
        course.setId(id);
        course.setCode(code);
        course.setName(name);
        course.setProgram(program);
        course.setSemesterCount(8);
        return course;
    }

    private Subject subject(Long id, String code) {
        Subject subject = new Subject();
        subject.setId(id);
        subject.setCode(code);
        subject.setName("Subject " + code);
        return subject;
    }
}
