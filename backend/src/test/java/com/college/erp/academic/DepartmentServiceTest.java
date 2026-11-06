package com.college.erp.academic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.college.erp.academic.domain.Department;
import com.college.erp.academic.dto.DepartmentRequest;
import com.college.erp.academic.dto.DepartmentResponse;
import com.college.erp.academic.repository.DepartmentRepository;
import com.college.erp.academic.repository.ProgramRepository;
import com.college.erp.academic.service.DepartmentService;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ResourceNotFoundException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DepartmentServiceTest {

    @Mock
    private DepartmentRepository departmentRepository;

    @Mock
    private ProgramRepository programRepository;

    private DepartmentService departmentService;

    @BeforeEach
    void setUp() {
        departmentService = new DepartmentService(departmentRepository, programRepository);
    }

    @Test
    void normalisesCodeAndTrimsDescriptionOnCreate() {
        when(departmentRepository.save(any(Department.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        DepartmentResponse response = departmentService.create(
                new DepartmentRequest(" cse ", " Computer Science ", "  B.Tech CSE  ", null));

        assertThat(response.code()).isEqualTo("CSE");
        assertThat(response.name()).isEqualTo("Computer Science");
        assertThat(response.description()).isEqualTo("B.Tech CSE");
        assertThat(response.active()).isTrue();

        ArgumentCaptor<Department> captor = ArgumentCaptor.forClass(Department.class);
        verify(departmentRepository).save(captor.capture());
        assertThat(captor.getValue().getCode()).isEqualTo("CSE");
    }

    @Test
    void treatsBlankDescriptionAsNull() {
        when(departmentRepository.save(any(Department.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        DepartmentResponse response = departmentService.create(
                new DepartmentRequest("ECE", "Electronics", "   ", true));

        assertThat(response.description()).isNull();
    }

    @Test
    void rejectsDuplicateCode() {
        when(departmentRepository.existsByCodeIgnoreCase("CSE")).thenReturn(true);

        assertThatThrownBy(() -> departmentService.create(
                new DepartmentRequest("cse", "Computer Science", null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");
        verify(departmentRepository, never()).save(any(Department.class));
    }

    @Test
    void rejectsDuplicateName() {
        when(departmentRepository.existsByCodeIgnoreCase("CSE")).thenReturn(false);
        when(departmentRepository.existsByNameIgnoreCase("Computer Science")).thenReturn(true);

        assertThatThrownBy(() -> departmentService.create(
                new DepartmentRequest("CSE", "Computer Science", null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    void refusesDeleteWhenProgramsExist() {
        Department department = department(5L, "CSE");
        when(departmentRepository.findById(5L)).thenReturn(Optional.of(department));
        when(programRepository.existsByDepartmentId(5L)).thenReturn(true);

        assertThatThrownBy(() -> departmentService.delete(5L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("deactivate it instead");
        verify(departmentRepository, never()).delete(any(Department.class));
    }

    @Test
    void deletesWhenNothingReferencesIt() {
        Department department = department(6L, "MECH");
        when(departmentRepository.findById(6L)).thenReturn(Optional.of(department));
        when(programRepository.existsByDepartmentId(6L)).thenReturn(false);

        departmentService.delete(6L);

        verify(departmentRepository).delete(department);
    }

    @Test
    void reportsMissingDepartmentOnUpdate() {
        when(departmentRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> departmentService.update(
                404L, new DepartmentRequest("CSE", "Computer Science", null, null)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("404");
    }

    private Department department(Long id, String code) {
        Department department = new Department();
        department.setId(id);
        department.setCode(code);
        department.setName(code + " Department");
        department.setActive(true);
        return department;
    }
}
