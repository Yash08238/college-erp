package com.college.erp.academic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.dto.AcademicYearRequest;
import com.college.erp.academic.dto.AcademicYearResponse;
import com.college.erp.academic.repository.AcademicYearRepository;
import com.college.erp.academic.repository.BatchRepository;
import com.college.erp.academic.repository.FacultySubjectAssignmentRepository;
import com.college.erp.academic.service.AcademicYearService;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.InvalidRequestException;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** The current-year flag is the most intricate Phase 1 invariant; these tests attack it. */
@ExtendWith(MockitoExtension.class)
class AcademicYearServiceTest {

    @Mock
    private AcademicYearRepository academicYearRepository;

    @Mock
    private BatchRepository batchRepository;

    @Mock
    private FacultySubjectAssignmentRepository facultySubjectAssignmentRepository;

    private AcademicYearService academicYearService;

    @BeforeEach
    void setUp() {
        academicYearService = new AcademicYearService(
                academicYearRepository, batchRepository, facultySubjectAssignmentRepository);
    }

    @Test
    void createWithCurrentFlagClearsOtherRowsBeforeSaving() {
        when(academicYearRepository.existsByCodeIgnoreCase("2026-27")).thenReturn(false);
        when(academicYearRepository.save(any(AcademicYear.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AcademicYearResponse response = academicYearService.create(
                new AcademicYearRequest("2026-27", LocalDate.parse("2026-06-01"),
                        LocalDate.parse("2027-05-31"), true, null));

        var order = inOrder(academicYearRepository);
        order.verify(academicYearRepository).clearCurrentFlag();
        order.verify(academicYearRepository).save(any(AcademicYear.class));
        assertThat(response.current()).isTrue();
    }

    @Test
    void createRejectsEndDateBeforeStartDate() {
        assertThatThrownBy(() -> academicYearService.create(
                new AcademicYearRequest("2027-28", LocalDate.parse("2027-06-01"),
                        LocalDate.parse("2026-01-01"), null, null)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("End date must be after the start date");
        verifyNoInteractions(academicYearRepository);
    }

    @Test
    void createRejectsDuplicateCode() {
        when(academicYearRepository.existsByCodeIgnoreCase("2026-27")).thenReturn(true);

        assertThatThrownBy(() -> academicYearService.create(
                new AcademicYearRequest("2026-27", LocalDate.parse("2026-06-01"),
                        LocalDate.parse("2027-05-31"), null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");
        verify(academicYearRepository, never()).save(any(AcademicYear.class));
    }

    @Test
    void updateMarksCurrentByClearingOthersExceptItself() {
        when(academicYearRepository.findById(5L)).thenReturn(Optional.of(year(5L, "2026-27")));
        when(academicYearRepository.existsByCodeIgnoreCaseAndIdNot("2026-27", 5L)).thenReturn(false);

        AcademicYearResponse response = academicYearService.update(
                5L, new AcademicYearRequest("2026-27", LocalDate.parse("2026-06-01"),
                        LocalDate.parse("2027-05-31"), true, null));

        verify(academicYearRepository).clearCurrentFlagExcept(5L);
        verify(academicYearRepository, never()).clearCurrentFlag();
        assertThat(response.current()).isTrue();
    }

    @Test
    void clearingTheCurrentFlagDoesNothingElseWhenUnsetting() {
        AcademicYear year = year(7L, "2026-27");
        when(academicYearRepository.findById(7L)).thenReturn(Optional.of(year));

        academicYearService.updateCurrent(7L, false);

        assertThat(year.isCurrent()).isFalse();
        verify(academicYearRepository, never()).clearCurrentFlagExcept(any());
    }

    @Test
    void deleteRefusesWhileBatchesReferenceTheYear() {
        when(academicYearRepository.findById(2L)).thenReturn(Optional.of(year(2L, "2027-28")));
        when(batchRepository.existsByAcademicYearId(2L)).thenReturn(true);

        assertThatThrownBy(() -> academicYearService.delete(2L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("deactivate it instead");
        verify(academicYearRepository, never()).delete(any(AcademicYear.class));
    }

    @Test
    void deleteRefusesWhileFacultyAllocationsReferenceTheYear() {
        when(academicYearRepository.findById(2L)).thenReturn(Optional.of(year(2L, "2027-28")));
        when(batchRepository.existsByAcademicYearId(2L)).thenReturn(false);
        when(facultySubjectAssignmentRepository.existsByAcademicYearId(2L)).thenReturn(true);

        assertThatThrownBy(() -> academicYearService.delete(2L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("faculty allocations");
    }

    @Test
    void deletesAnUnreferencedYear() {
        AcademicYear year = year(3L, "2030-31");
        when(academicYearRepository.findById(3L)).thenReturn(Optional.of(year));
        when(batchRepository.existsByAcademicYearId(3L)).thenReturn(false);
        when(facultySubjectAssignmentRepository.existsByAcademicYearId(3L)).thenReturn(false);

        academicYearService.delete(3L);

        verify(academicYearRepository).delete(year);
    }

    @Test
    void normalisesCodeToUpperCase() {
        when(academicYearRepository.existsByCodeIgnoreCase(any())).thenReturn(false);
        when(academicYearRepository.save(any(AcademicYear.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        academicYearService.create(new AcademicYearRequest("  ab-26 ", LocalDate.parse("2026-01-01"),
                LocalDate.parse("2026-12-31"), null, null));

        ArgumentCaptor<AcademicYear> captor = ArgumentCaptor.forClass(AcademicYear.class);
        verify(academicYearRepository).save(captor.capture());
        assertThat(captor.getValue().getCode()).isEqualTo("AB-26");
    }

    private AcademicYear year(Long id, String code) {
        AcademicYear year = new AcademicYear();
        year.setId(id);
        year.setCode(code);
        year.setStartDate(LocalDate.parse("2026-06-01"));
        year.setEndDate(LocalDate.parse("2027-05-31"));
        year.setCurrent(false);
        year.setActive(true);
        return year;
    }
}
