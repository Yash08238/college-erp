package com.college.erp.timetable.service;

import com.college.erp.academic.domain.Section;
import com.college.erp.academic.domain.Subject;
import com.college.erp.academic.repository.FacultySubjectAssignmentRepository;
import com.college.erp.academic.repository.SectionRepository;
import com.college.erp.academic.repository.SubjectRepository;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.attendance.service.StudentContext;
import com.college.erp.common.api.PageResponse;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ForbiddenOperationException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.common.locking.TimetableWriteLock;
import com.college.erp.common.query.PageRequests;
import com.college.erp.common.query.SortSanitizer;
import com.college.erp.security.AppUserDetails;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import com.college.erp.timetable.domain.Timetable;
import com.college.erp.timetable.domain.TimetableSlot;
import com.college.erp.timetable.domain.TimetableStatus;
import com.college.erp.timetable.dto.MyTimetableResponse;
import com.college.erp.timetable.dto.TimetableDetailResponse;
import com.college.erp.timetable.dto.TimetableRequest;
import com.college.erp.timetable.dto.TimetableResponse;
import com.college.erp.timetable.dto.TimetableSlotRequest;
import com.college.erp.timetable.dto.TimetableSlotResponse;
import com.college.erp.timetable.repository.TimetableRepository;
import com.college.erp.timetable.repository.TimetableSlotCount;
import com.college.erp.timetable.repository.TimetableSlotRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Weekly timetables: the coordinator's editor and the read-only views of the people it affects.
 *
 * <p>Visibility is decided here, not in the controller. A faculty member can only ever see their own
 * slots, a student only their own section and only once it is published, so no query parameter can
 * widen what a caller reads.
 *
 * <p>Every write takes {@link TimetableWriteLock} before it reads, because each rule in this class is
 * "read, then insert": without the lock two coordinators can both see a free room.
 */
@Service
@Transactional(readOnly = true)
public class TimetableService {

    private static final Set<String> SORTABLE = Set.of("createdAt", "status", "section.name");
    private static final Sort DEFAULT_SORT = Sort.by("section.name").ascending();

    private final TimetableRepository timetableRepository;
    private final TimetableSlotRepository timetableSlotRepository;
    private final SectionRepository sectionRepository;
    private final SubjectRepository subjectRepository;
    private final UserAccountRepository userAccountRepository;
    private final FacultySubjectAssignmentRepository facultySubjectAssignmentRepository;
    private final TimetableConflictChecker conflictChecker;
    private final StudentContext studentContext;
    private final TimetableWriteLock writeLock;
    private final AuditRecorder auditRecorder;

    public TimetableService(
            TimetableRepository timetableRepository,
            TimetableSlotRepository timetableSlotRepository,
            SectionRepository sectionRepository,
            SubjectRepository subjectRepository,
            UserAccountRepository userAccountRepository,
            FacultySubjectAssignmentRepository facultySubjectAssignmentRepository,
            TimetableConflictChecker conflictChecker,
            StudentContext studentContext,
            TimetableWriteLock writeLock,
            AuditRecorder auditRecorder) {
        this.timetableRepository = timetableRepository;
        this.timetableSlotRepository = timetableSlotRepository;
        this.sectionRepository = sectionRepository;
        this.subjectRepository = subjectRepository;
        this.userAccountRepository = userAccountRepository;
        this.facultySubjectAssignmentRepository = facultySubjectAssignmentRepository;
        this.conflictChecker = conflictChecker;
        this.studentContext = studentContext;
        this.writeLock = writeLock;
        this.auditRecorder = auditRecorder;
    }

    public PageResponse<TimetableResponse> list(
            int page, int size, String sort, String search, String status, Long sectionId) {
        Sort resolvedSort = SortSanitizer.sanitize(sort, DEFAULT_SORT, SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);
        TimetableStatus statusFilter = parseStatus(status);

        Specification<Timetable> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("section").get("name")), like),
                        cb.like(cb.lower(root.get("section").get("batch").get("name")), like),
                        cb.like(cb.lower(root.get("section").get("batch").get("course").get("code")), like),
                        cb.like(cb.lower(root.get("section").get("batch").get("course").get("name")), like)));
            }
            if (statusFilter != null) {
                predicates.add(cb.equal(root.get("status"), statusFilter));
            }
            if (sectionId != null) {
                predicates.add(cb.equal(root.get("section").get("id"), sectionId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Timetable> result = timetableRepository.findAll(specification, pageable);
        Map<Long, Long> counts = slotCounts(result.getContent());
        return PageResponse.from(result, timetable ->
                TimetableResponse.from(timetable, counts.getOrDefault(timetable.getId(), 0L)));
    }

    public TimetableDetailResponse get(Long id, AppUserDetails principal) {
        Timetable timetable = timetableRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Timetable", id));
        List<TimetableSlot> slots =
                timetableSlotRepository.findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(id);
        List<TimetableSlotResponse> visible = visibleSlots(timetable, slots, principal);
        return new TimetableDetailResponse(
                TimetableResponse.from(timetable, slots.size()), visible);
    }

    /** The signed-in student's section week, or the signed-in faculty member's own classes. */
    public MyTimetableResponse readMine(AppUserDetails principal) {
        if (RoleCode.FACULTY.name().equals(principal.getRoleCode())) {
            List<TimetableSlot> slots = timetableSlotRepository.findByFacultyIdAndTimetableStatus(
                    principal.getId(), TimetableStatus.PUBLISHED);
            return new MyTimetableResponse(
                    "FACULTY",
                    true,
                    null,
                    null,
                    null,
                    null,
                    null,
                    slots.stream().map(TimetableSlotResponse::from).toList());
        }
        if (!RoleCode.STUDENT.name().equals(principal.getRoleCode())) {
            throw new ForbiddenOperationException(
                    "Only students and faculty have a personal timetable.");
        }

        Long sectionId = studentContext.requireActiveSectionId(principal.getId());
        Section section = sectionRepository.findById(sectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Section", sectionId));
        Timetable timetable = timetableRepository.findBySectionId(sectionId).orElse(null);
        boolean published = timetable != null && timetable.getStatus() == TimetableStatus.PUBLISHED;
        List<TimetableSlotResponse> slots = published
                ? timetableSlotRepository
                        .findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(timetable.getId())
                        .stream().map(TimetableSlotResponse::from).toList()
                : List.of();
        return new MyTimetableResponse(
                "STUDENT",
                published,
                section.getId(),
                section.getName(),
                section.getBatch().getName(),
                section.getBatch().getCourse().getName(),
                section.getBatch().getAcademicYear().getCode(),
                slots);
    }

    @Transactional
    public TimetableResponse create(TimetableRequest request, Long actorId) {
        writeLock.acquire();
        Section section = sectionRepository.findById(request.sectionId())
                .orElseThrow(() -> new ResourceNotFoundException("Section", request.sectionId()));
        if (!section.isActive()) {
            throw new BusinessRuleException(
                    "Section " + section.getName() + " is inactive and cannot be timetabled.");
        }
        if (timetableRepository.existsBySectionId(section.getId())) {
            throw new ConflictException(
                    "Section " + section.getName() + " already has a timetable.");
        }

        Timetable timetable = new Timetable();
        timetable.setSection(section);
        Timetable saved = timetableRepository.save(timetable);

        auditRecorder.record(actorId, "TIMETABLE_CREATED", "TIMETABLE", saved.getId(),
                "section=" + section.getName());
        return TimetableResponse.from(saved, 0);
    }

    @Transactional
    public TimetableSlotResponse addSlot(
            Long timetableId, TimetableSlotRequest request, Long actorId) {
        writeLock.acquire();
        Timetable timetable = requireDraftTimetable(timetableId);
        SlotValues values = validate(timetable, request, null);

        TimetableSlot slot = new TimetableSlot();
        slot.setTimetable(timetable);
        apply(slot, values);
        TimetableSlot saved = timetableSlotRepository.save(slot);

        auditRecorder.record(actorId, "TIMETABLE_SLOT_ADDED", "TIMETABLE_SLOT", saved.getId(),
                describe(timetable.getSection(), values));
        return TimetableSlotResponse.from(saved);
    }

    @Transactional
    public TimetableSlotResponse updateSlot(
            Long timetableId, Long slotId, TimetableSlotRequest request, Long actorId) {
        writeLock.acquire();
        Timetable timetable = requireDraftTimetable(timetableId);
        TimetableSlot slot = timetableSlotRepository.findByIdAndTimetableId(slotId, timetableId)
                .orElseThrow(() -> new ResourceNotFoundException("Timetable slot", slotId));

        String before = describe(timetable.getSection(), SlotValues.of(slot));
        SlotValues values = validate(timetable, request, slot.getId());
        apply(slot, values);
        TimetableSlot saved = timetableSlotRepository.save(slot);

        auditRecorder.record(actorId, "TIMETABLE_SLOT_UPDATED", "TIMETABLE_SLOT", saved.getId(),
                "from [" + before + "] to [" + describe(timetable.getSection(), values) + "]");
        return TimetableSlotResponse.from(saved);
    }

    @Transactional
    public void removeSlot(Long timetableId, Long slotId, Long actorId) {
        writeLock.acquire();
        Timetable timetable = requireDraftTimetable(timetableId);
        TimetableSlot slot = timetableSlotRepository.findByIdAndTimetableId(slotId, timetableId)
                .orElseThrow(() -> new ResourceNotFoundException("Timetable slot", slotId));

        String details = describe(timetable.getSection(), SlotValues.of(slot));
        timetableSlotRepository.delete(slot);
        auditRecorder.record(actorId, "TIMETABLE_SLOT_REMOVED", "TIMETABLE_SLOT", slotId, details);
    }

    /**
     * Loads the header for a write. The row lock serialises publish against slot edits, and a
     * published week is frozen: the supported correction is to cancel or reschedule the individual
     * lectures, which keeps the generated sessions and the pattern from drifting apart.
     */
    private Timetable requireDraftTimetable(Long timetableId) {
        Timetable timetable = timetableRepository.findByIdForUpdate(timetableId)
                .orElseThrow(() -> new ResourceNotFoundException("Timetable", timetableId));
        if (timetable.getStatus() != TimetableStatus.DRAFT) {
            throw new BusinessRuleException("The timetable of section "
                    + timetable.getSection().getName()
                    + " is published. Cancel or reschedule the individual lectures instead.");
        }
        return timetable;
    }

    /** Every rule a slot must satisfy before it can hold a time band. */
    private SlotValues validate(Timetable timetable, TimetableSlotRequest request, Long excludeSlotId) {
        Section section = timetable.getSection();
        if (!section.isActive()) {
            throw new BusinessRuleException(
                    "Section " + section.getName() + " is inactive and cannot be timetabled.");
        }

        Subject subject = subjectRepository.findById(request.subjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Subject", request.subjectId()));
        if (!subject.isActive()) {
            throw new BusinessRuleException(
                    "Subject " + subject.getCode() + " is inactive and cannot be scheduled.");
        }
        if (!subject.getCourse().getId().equals(section.getBatch().getCourse().getId())) {
            throw new BusinessRuleException("Subject " + subject.getCode()
                    + " belongs to a different course than section " + section.getName() + ".");
        }

        UserAccount faculty = userAccountRepository.findById(request.facultyUserId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Faculty account", request.facultyUserId()));
        if (!faculty.isActive() || !RoleCode.FACULTY.name().equals(faculty.getRole().getCode())) {
            throw new InvalidRequestException(
                    "Account " + faculty.getUsername() + " is not an active faculty account.");
        }
        Long academicYearId = section.getBatch().getAcademicYear().getId();
        if (!facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
                        faculty.getId(), subject.getId(), section.getId(), academicYearId)) {
            throw new BusinessRuleException("Faculty " + faculty.getFullName()
                    + " is not allocated to " + subject.getCode() + " in section "
                    + section.getName() + " for academic year "
                    + section.getBatch().getAcademicYear().getCode() + ".");
        }

        if (!request.endTime().isAfter(request.startTime())) {
            throw new InvalidRequestException("The end time must be after the start time.");
        }
        String room = request.room().trim();
        if (room.isEmpty()) {
            throw new InvalidRequestException("A room is required.");
        }

        conflictChecker.requireNoConflict(section, faculty, room, request.dayOfWeek(),
                request.startTime(), request.endTime(), excludeSlotId);
        return new SlotValues(subject, faculty, request.dayOfWeek(),
                request.startTime(), request.endTime(), room);
    }

    private static void apply(TimetableSlot slot, SlotValues values) {
        slot.setSubject(values.subject());
        slot.setFaculty(values.faculty());
        slot.setDayOfWeek(values.dayOfWeek());
        slot.setStartTime(values.startTime());
        slot.setEndTime(values.endTime());
        slot.setRoom(values.room());
    }

    private List<TimetableSlotResponse> visibleSlots(
            Timetable timetable, List<TimetableSlot> slots, AppUserDetails principal) {
        String role = principal.getRoleCode();
        if (isOversight(role)) {
            return slots.stream().map(TimetableSlotResponse::from).toList();
        }
        if (RoleCode.FACULTY.name().equals(role)) {
            // A week is at most a few dozen rows, so filtering in memory is cheaper than a second
            // query and cannot leak another teacher's slots.
            return slots.stream()
                    .filter(slot -> slot.getFaculty().getId().equals(principal.getId()))
                    .map(TimetableSlotResponse::from)
                    .toList();
        }
        if (RoleCode.STUDENT.name().equals(role)) {
            Long sectionId = studentContext.requireActiveSectionId(principal.getId());
            if (!sectionId.equals(timetable.getSection().getId())) {
                throw new ForbiddenOperationException(
                        "This timetable belongs to a different section.");
            }
            if (timetable.getStatus() != TimetableStatus.PUBLISHED) {
                throw new ForbiddenOperationException(
                        "Your timetable has not been published yet.");
            }
            return slots.stream().map(TimetableSlotResponse::from).toList();
        }
        throw new ForbiddenOperationException("This role cannot read timetables.");
    }

    private Map<Long, Long> slotCounts(List<Timetable> timetables) {
        if (timetables.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = timetables.stream().map(Timetable::getId).toList();
        Map<Long, Long> counts = new HashMap<>();
        for (TimetableSlotCount row : timetableSlotRepository.countByTimetableIds(ids)) {
            counts.put(row.getTimetableId(), row.getSlotCount());
        }
        return counts;
    }

    private static boolean isOversight(String role) {
        return RoleCode.SUPER_ADMIN.name().equals(role)
                || RoleCode.TIMETABLE_COORDINATOR.name().equals(role);
    }

    private static TimetableStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return TimetableStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new InvalidRequestException("Unknown timetable status '" + status
                    + "'. Allowed: DRAFT, PUBLISHED");
        }
    }

    private static String describe(Section section, SlotValues values) {
        return "section=" + section.getName()
                + " subject=" + values.subject().getCode()
                + " " + TimetableSlotResponse.dayName(values.dayOfWeek())
                + " " + values.startTime() + "-" + values.endTime()
                + " room=" + values.room()
                + " faculty=" + values.faculty().getFullName();
    }

    /** The validated, persisted-shape values of one slot. */
    private record SlotValues(
            Subject subject,
            UserAccount faculty,
            int dayOfWeek,
            LocalTime startTime,
            LocalTime endTime,
            String room) {

        static SlotValues of(TimetableSlot slot) {
            return new SlotValues(slot.getSubject(), slot.getFaculty(), slot.getDayOfWeek(),
                    slot.getStartTime(), slot.getEndTime(), slot.getRoom());
        }
    }
}
