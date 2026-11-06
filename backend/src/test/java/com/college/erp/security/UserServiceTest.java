package com.college.erp.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.dto.UserCreateRequest;
import com.college.erp.security.dto.UserResponse;
import com.college.erp.security.port.UserReferenceChecker;
import com.college.erp.security.repository.RoleRepository;
import com.college.erp.security.repository.UserAccountRepository;
import com.college.erp.security.service.UserService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private UserReferenceChecker userReferenceChecker;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(
                userAccountRepository, roleRepository, passwordEncoder, userReferenceChecker);
    }

    @Test
    void createsAccountWithNormalisedEmailAndHashedPassword() {
        when(roleRepository.findByCode("STUDENT")).thenReturn(Optional.of(role("STUDENT")));
        when(passwordEncoder.encode("Secret123")).thenReturn("bcrypt-hash");
        when(userAccountRepository.save(any(UserAccount.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = userService.create(
                new UserCreateRequest("student1", "  Student@Example.COM ", "Secret123", " Student One ", "student"));

        assertThat(response.email()).isEqualTo("student@example.com");
        assertThat(response.fullName()).isEqualTo("Student One");
        assertThat(response.role()).isEqualTo("STUDENT");
        assertThat(response.status()).isEqualTo(AccountStatus.ACTIVE.name());

        ArgumentCaptor<UserAccount> captor = ArgumentCaptor.forClass(UserAccount.class);
        verify(userAccountRepository).save(captor.capture());
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("bcrypt-hash");
    }

    @Test
    void rejectsDuplicateUsername() {
        when(userAccountRepository.existsByUsernameIgnoreCase("student1")).thenReturn(true);

        assertThatThrownBy(() -> userService.create(
                new UserCreateRequest("student1", "s@example.com", "Secret123", "Student", "STUDENT")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already taken");
        verify(userAccountRepository, never()).save(any(UserAccount.class));
    }

    @Test
    void rejectsUnknownRole() {
        when(userAccountRepository.existsByUsernameIgnoreCase(anyString())).thenReturn(false);
        when(userAccountRepository.existsByEmailIgnoreCase(anyString())).thenReturn(false);

        assertThatThrownBy(() -> userService.create(
                new UserCreateRequest("wizard1", "w@example.com", "Secret123", "Wizard", "WIZARD")))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Unknown role");
    }

    @Test
    void refusesToDeactivateTheLastActiveSuperAdmin() {
        UserAccount admin = account(1L, "superadmin", "SUPER_ADMIN", AccountStatus.ACTIVE);
        when(userAccountRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userAccountRepository.countByRoleCodeAndStatus("SUPER_ADMIN", AccountStatus.ACTIVE))
                .thenReturn(1L);

        assertThatThrownBy(() -> userService.updateStatus(1L, false, 99L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("last active SUPER_ADMIN");
    }

    @Test
    void refusesSelfDeactivation() {
        UserAccount admin = account(4L, "other-admin", "SUPER_ADMIN", AccountStatus.ACTIVE);
        when(userAccountRepository.findById(4L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> userService.updateStatus(4L, false, 4L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("your own account");
    }

    @Test
    void refusesToDeleteReferencedAccount() {
        UserAccount faculty = account(11L, "faculty1", "FACULTY", AccountStatus.ACTIVE);
        when(userAccountRepository.findById(11L)).thenReturn(Optional.of(faculty));
        when(userReferenceChecker.isReferenced(11L)).thenReturn(true);

        assertThatThrownBy(() -> userService.delete(11L, 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("deactivate it instead");
        verify(userAccountRepository, never()).delete(any(UserAccount.class));
    }

    private Role role(String code) {
        Role role = new Role();
        role.setId(3L);
        role.setCode(code);
        role.setName(code);
        return role;
    }

    private UserAccount account(Long id, String username, String roleCode, AccountStatus status) {
        UserAccount account = new UserAccount();
        account.setId(id);
        account.setUsername(username);
        account.setEmail(username + "@test.local");
        account.setFullName("Test User");
        account.setPasswordHash("hash");
        account.setRole(role(roleCode));
        account.setStatus(status);
        return account;
    }
}
