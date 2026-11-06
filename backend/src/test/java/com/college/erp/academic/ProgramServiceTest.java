package com.college.erp.academic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.college.erp.academic.domain.Department;
import com.college.erp.academic.domain.Program;
import com.college.erp.academic.dto.ProgramRequest;
import com.college.erp.academic.dto.ProgramResponse;
import com.college.erp.academic.repository.CourseRepository;
import com.college.erp.academic.repository.DepartmentRepository;
import com.college.erp.academic.repository.ProgramRepository;
import com.college.erp.academic.service.ProgramService;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProgramServiceTest {

    @Mock
    private ProgramRepository programRepository;

    @Mock
    private DepartmentRepository departmentRepository;

    @Mock
    private CourseRepository courseRepository;

    private ProgramService programService;

    @BeforeEach
    void setUp() {
        programService = new ProgramService(programRepository, departmentRepository, courseRepository);
    }

    @Test
    void createNormalisesCodeDegreeLevelAndName() {
        when(departmentRepository.findById(1L)).thenReturn(Optional.of(department()));
        when(programRepository.save(any(Program.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ProgramResponse response = programService.create(new ProgramRequest(
                1L, " btech-cse ", " B.Tech CSE ", " ug ", 4, null));

        assertThat(response.code()).isEqualTo("BTECH-CSE");
        assertThat(response.name()).isEqualTo("B.Tech CSE");
        assertThat(response.degreeLevel()).isEqualTo("UG");
        assertThat(response.durationYears()).isEqualTo(4);
        assertThat(response.active()).isTrue();
    }

    @Test
    void rejectsDuplicateCodeWithinTheDepartment() {
        when(departmentRepository.findById(1L)).thenReturn(Optional.of(department()));
        when(programRepository.existsByDepartmentIdAndCodeIgnoreCase(1L, "BTECH-CSE")).thenReturn(true);

        assertThatThrownBy(() -> programService.create(new ProgramRequest(
                1L, "BTECH-CSE", "B.Tech CSE", "UG", 4, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists in this department");
        verify(programRepository, never()).save(any(Program.class));
    }

    @Test
    void rejectsUnknownDegreeLevel() {
        when(departmentRepository.findById(1L)).thenReturn(Optional.of(department()));

        assertThatThrownBy(() -> programService.create(new ProgramRequest(
                1L, "PHD-CS", "PhD", "PHD", 3, null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("UG, PG, DIPLOMA, CERTIFICATE");
    }

    @Test
    void rejectsDurationOutOfRange() {
        when(departmentRepository.findById(1L)).thenReturn(Optional.of(department()));

        assertThatThrownBy(() -> programService.create(new ProgramRequest(
                1L, "SHORT", "Too Short", "UG", 0, null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("between 1 and 6");
    }

    @Test
    void refusesDeleteWhileCoursesExist() {
        Program program = program(9L, "BTECH-CSE");
        when(programRepository.findById(9L)).thenReturn(Optional.of(program));
        when(courseRepository.existsByProgramId(9L)).thenReturn(true);

        assertThatThrownBy(() -> programService.delete(9L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("deactivate it instead");
        verify(programRepository, never()).delete(any(Program.class));
    }

    @Test
    void deletesUnreferencedProgram() {
        Program program = program(10L, "MTECH-CS");
        when(programRepository.findById(10L)).thenReturn(Optional.of(program));
        when(courseRepository.existsByProgramId(10L)).thenReturn(false);

        programService.delete(10L);

        verify(programRepository).delete(program);
    }

    @Test
    void reportsMissingProgramOnUpdate() {
        when(programRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> programService.update(
                404L, new ProgramRequest(1L, "X-Y", "Missing", "UG", 2, null)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("404");
    }

    private Department department() {
        Department department = new Department();
        department.setId(1L);
        department.setCode("CSE");
        department.setName("Computer Science");
        department.setActive(true);
        return department;
    }

    private Program program(Long id, String code) {
        Program program = new Program();
        program.setId(id);
        program.setDepartment(department());
        program.setCode(code);
        program.setName(code + " Program");
        program.setDegreeLevel("UG");
        program.setDurationYears(4);
        program.setActive(true);
        return program;
    }
}
