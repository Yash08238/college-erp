package com.college.erp.academic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Subject;
import com.college.erp.academic.dto.SubjectRequest;
import com.college.erp.academic.dto.SubjectResponse;
import com.college.erp.academic.repository.CourseRepository;
import com.college.erp.academic.repository.FacultySubjectAssignmentRepository;
import com.college.erp.academic.repository.SubjectPrerequisiteRepository;
import com.college.erp.academic.repository.SubjectRepository;
import com.college.erp.academic.service.SubjectService;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.InvalidRequestException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SubjectServiceTest {

    @Mock
    private SubjectRepository subjectRepository;

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private FacultySubjectAssignmentRepository facultySubjectAssignmentRepository;

    @Mock
    private SubjectPrerequisiteRepository subjectPrerequisiteRepository;

    private SubjectService subjectService;

    @BeforeEach
    void setUp() {
        subjectService = new SubjectService(
                subjectRepository,
                courseRepository,
                facultySubjectAssignmentRepository,
                subjectPrerequisiteRepository);
    }

    @Test
    void createNormalisesCodeAndTrimsName() {
        when(courseRepository.findById(2L)).thenReturn(Optional.of(course()));
        when(subjectRepository.save(any(Subject.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        SubjectResponse response = subjectService.create(new SubjectRequest(
                2L, " cs101 ", " Programming Fundamentals ", 4, 1, null));

        assertThat(response.courseId()).isEqualTo(2L);
        assertThat(response.code()).isEqualTo("CS101");
        assertThat(response.name()).isEqualTo("Programming Fundamentals");
        assertThat(response.credits()).isEqualTo(4);
        assertThat(response.active()).isTrue();
    }

    @Test
    void rejectsCreditsOutsideRange() {
        when(courseRepository.findById(2L)).thenReturn(Optional.of(course()));

        assertThatThrownBy(() -> subjectService.create(new SubjectRequest(
                2L, "CS199", "Too Many Credits", 25, 1, null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("between 1 and 20");
        verify(subjectRepository, never()).save(any(Subject.class));
    }

    @Test
    void rejectsDuplicateCodeWithinTheCourse() {
        when(courseRepository.findById(2L)).thenReturn(Optional.of(course()));
        when(subjectRepository.existsByCourseIdAndCodeIgnoreCase(2L, "CS101")).thenReturn(true);

        assertThatThrownBy(() -> subjectService.create(new SubjectRequest(
                2L, "CS101", "Another CS101", 4, 1, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists in this course");
    }

    @Test
    void deleteRefusesWhileFacultyAllocationsExist() {
        Subject subject = subject(11L, "CS101");
        when(subjectRepository.findById(11L)).thenReturn(Optional.of(subject));
        when(facultySubjectAssignmentRepository.existsBySubjectId(11L)).thenReturn(true);

        assertThatThrownBy(() -> subjectService.delete(11L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("deactivate it instead");
        verify(subjectRepository, never()).delete(any(Subject.class));
    }

    @Test
    void deleteRefusesWhenSubjectIsAPreRequisiteOfAnother() {
        Subject subject = subject(12L, "CS201");
        when(subjectRepository.findById(12L)).thenReturn(Optional.of(subject));
        when(facultySubjectAssignmentRepository.existsBySubjectId(12L)).thenReturn(false);
        when(subjectPrerequisiteRepository.existsBySubjectId(12L)).thenReturn(false);
        when(subjectPrerequisiteRepository.existsByPrerequisiteSubjectId(12L)).thenReturn(true);

        assertThatThrownBy(() -> subjectService.delete(12L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("prerequisite links");
    }

    @Test
    void deletesSubjectWithoutReferences() {
        Subject subject = subject(13L, "CS301");
        when(subjectRepository.findById(13L)).thenReturn(Optional.of(subject));
        when(facultySubjectAssignmentRepository.existsBySubjectId(13L)).thenReturn(false);
        when(subjectPrerequisiteRepository.existsBySubjectId(13L)).thenReturn(false);
        when(subjectPrerequisiteRepository.existsByPrerequisiteSubjectId(13L)).thenReturn(false);

        subjectService.delete(13L);

        verify(subjectRepository).delete(subject);
    }

    private Course course() {
        Course course = new Course();
        course.setId(2L);
        course.setCode("CSE-2026");
        course.setName("CSE 2026");
        course.setSemesterCount(8);
        course.setActive(true);
        return course;
    }

    private Subject subject(Long id, String code) {
        Subject subject = new Subject();
        subject.setId(id);
        subject.setCourse(course());
        subject.setCode(code);
        subject.setName(code + " Subject");
        subject.setCredits(4);
        subject.setSemesterNumber(1);
        subject.setActive(true);
        return subject;
    }
}
