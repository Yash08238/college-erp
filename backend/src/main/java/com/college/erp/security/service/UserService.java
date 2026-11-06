package com.college.erp.security.service;

import com.college.erp.common.api.PageResponse;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.common.query.PageRequests;
import com.college.erp.common.query.SortSanitizer;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.dto.PasswordResetRequest;
import com.college.erp.security.dto.UserCreateRequest;
import com.college.erp.security.dto.UserResponse;
import com.college.erp.security.dto.UserUpdateRequest;
import com.college.erp.security.port.UserReferenceChecker;
import com.college.erp.security.repository.RoleRepository;
import com.college.erp.security.repository.UserAccountRepository;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserService {

    private static final Set<String> SORTABLE = Set.of("username", "email", "fullName", "status", "createdAt");

    private final UserAccountRepository userAccountRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserReferenceChecker userReferenceChecker;

    public UserService(
            UserAccountRepository userAccountRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            UserReferenceChecker userReferenceChecker) {
        this.userAccountRepository = userAccountRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.userReferenceChecker = userReferenceChecker;
    }

    public PageResponse<UserResponse> list(
            int page, int size, String sort, String search, String role, String status) {
        AccountStatus statusFilter = parseStatus(status);
        String roleFilter = parseRole(role);
        Sort resolvedSort = SortSanitizer.sanitize(sort, Sort.by("username").ascending(), SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);

        Specification<UserAccount> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("username")), like),
                        cb.like(cb.lower(root.get("email")), like),
                        cb.like(cb.lower(root.get("fullName")), like)));
            }
            if (roleFilter != null) {
                predicates.add(cb.equal(root.get("role").get("code"), roleFilter));
            }
            if (statusFilter != null) {
                predicates.add(cb.equal(root.get("status"), statusFilter));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<UserAccount> result = userAccountRepository.findAll(specification, pageable);
        return PageResponse.from(result, UserResponse::from);
    }

    public UserResponse get(Long id) {
        return UserResponse.from(requireUser(id));
    }

    @Transactional
    public UserResponse create(UserCreateRequest request) {
        String username = request.username().trim();
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userAccountRepository.existsByUsernameIgnoreCase(username)) {
            throw new ConflictException("Username '" + username + "' is already taken");
        }
        if (userAccountRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Email '" + email + "' is already registered");
        }

        UserAccount account = new UserAccount();
        account.setUsername(username);
        account.setEmail(email);
        account.setFullName(request.fullName().trim());
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        account.setRole(requireRole(request.role()));
        account.setStatus(AccountStatus.ACTIVE);
        return UserResponse.from(userAccountRepository.save(account));
    }

    @Transactional
    public UserResponse update(Long id, UserUpdateRequest request) {
        UserAccount account = requireUser(id);
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userAccountRepository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new ConflictException("Email '" + email + "' is already registered");
        }
        Role role = requireRole(request.role());
        if (!role.getCode().equals(account.getRole().getCode())) {
            assertNotLastActiveSuperAdmin(account);
        }
        account.setEmail(email);
        account.setFullName(request.fullName().trim());
        account.setRole(role);
        return UserResponse.from(account);
    }

    @Transactional
    public UserResponse updateStatus(Long id, boolean activating, Long actorId) {
        UserAccount account = requireUser(id);
        if (account.getId().equals(actorId) && !activating) {
            throw new BusinessRuleException("You cannot deactivate your own account");
        }
        if (!activating) {
            assertNotLastActiveSuperAdmin(account);
        }
        account.setStatus(activating ? AccountStatus.ACTIVE : AccountStatus.INACTIVE);
        return UserResponse.from(account);
    }

    @Transactional
    public void resetPassword(Long id, PasswordResetRequest request) {
        UserAccount account = requireUser(id);
        account.setPasswordHash(passwordEncoder.encode(request.newPassword()));
    }

    @Transactional
    public void delete(Long id, Long actorId) {
        UserAccount account = requireUser(id);
        if (account.getId().equals(actorId)) {
            throw new BusinessRuleException("You cannot delete your own account");
        }
        if (userReferenceChecker.isReferenced(id)) {
            throw new BusinessRuleException(
                    "This account is referenced by academic records; deactivate it instead of deleting");
        }
        assertNotLastActiveSuperAdmin(account);
        userAccountRepository.delete(account);
    }

    private UserAccount requireUser(Long id) {
        return userAccountRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
    }

    private Role requireRole(String rawRole) {
        String code = parseRole(rawRole);
        if (code == null) {
            throw new InvalidRequestException("Role is required");
        }
        return roleRepository.findByCode(code)
                .orElseThrow(() -> new InvalidRequestException("Unknown role '" + rawRole + "'"));
    }

    private String parseRole(String rawRole) {
        if (rawRole == null || rawRole.isBlank()) {
            return null;
        }
        String code = rawRole.trim().toUpperCase(Locale.ROOT);
        if (!RoleCode.isKnown(code)) {
            throw new InvalidRequestException("Unknown role '" + rawRole + "'");
        }
        return code;
    }

    private AccountStatus parseStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return null;
        }
        try {
            return AccountStatus.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new InvalidRequestException("Status must be ACTIVE or INACTIVE");
        }
    }

    private void assertNotLastActiveSuperAdmin(UserAccount account) {
        boolean isActiveSuperAdmin = account.isActive()
                && RoleCode.SUPER_ADMIN.name().equals(account.getRole().getCode());
        if (!isActiveSuperAdmin) {
            return;
        }
        long activeSuperAdmins = userAccountRepository.countByRoleCodeAndStatus(
                RoleCode.SUPER_ADMIN.name(), AccountStatus.ACTIVE);
        if (activeSuperAdmins <= 1) {
            throw new BusinessRuleException(
                    "Cannot remove or deactivate the last active SUPER_ADMIN account");
        }
    }
}
