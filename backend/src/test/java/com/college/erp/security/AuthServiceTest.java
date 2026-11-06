package com.college.erp.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.college.erp.common.exception.AccountDisabledException;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.dto.LoginRequest;
import com.college.erp.security.dto.LoginResponse;
import com.college.erp.security.repository.UserAccountRepository;
import com.college.erp.security.service.AuthService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtService jwtService;

    @Mock
    private UserAccountRepository userAccountRepository;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(authenticationManager, jwtService, userAccountRepository);
    }

    @Test
    void returnsTokenAndUserOnValidCredentials() {
        UserAccount account = account(7L, "student1", "STUDENT");
        AppUserDetails principal = AppUserDetails.from(account);
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(new UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities()));
        when(userAccountRepository.findById(7L)).thenReturn(Optional.of(account));
        when(jwtService.generateToken(account)).thenReturn("signed-token");
        when(jwtService.getTtlSeconds()).thenReturn(1800L);

        LoginResponse response = authService.login(new LoginRequest("student1", "Secret123"));

        assertThat(response.accessToken()).isEqualTo("signed-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresInSeconds()).isEqualTo(1800L);
        assertThat(response.user().username()).isEqualTo("student1");
        assertThat(response.user().role()).isEqualTo("STUDENT");
        verify(authenticationManager).authenticate(any(Authentication.class));
    }

    @Test
    void reportsDeactivatedAccountInsteadOfGenericUnauthorised() {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new DisabledException("Account is disabled"));

        assertThatThrownBy(() -> authService.login(new LoginRequest("student1", "Secret123")))
                .isInstanceOf(AccountDisabledException.class)
                .hasMessageContaining("deactivated");
    }

    @Test
    void propagatesBadCredentials() {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.login(new LoginRequest("student1", "wrong")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void currentUserReadsFreshAccountState() {
        UserAccount account = account(9L, "faculty1", "FACULTY");
        when(userAccountRepository.findById(9L)).thenReturn(Optional.of(account));

        assertThat(authService.currentUser(AppUserDetails.from(account)).role()).isEqualTo("FACULTY");
    }

    private UserAccount account(Long id, String username, String roleCode) {
        Role role = new Role();
        role.setId(2L);
        role.setCode(roleCode);
        role.setName(roleCode);

        UserAccount account = new UserAccount();
        account.setId(id);
        account.setUsername(username);
        account.setEmail(username + "@test.local");
        account.setFullName("Test User");
        account.setPasswordHash("irrelevant-hash");
        account.setRole(role);
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }
}
