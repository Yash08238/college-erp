package com.college.erp.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.UserAccount;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-value-with-at-least-32-bytes";

    private final JwtService jwtService = new JwtService(SECRET, 30);

    @Test
    void issuesTokenWithUsernameSubject() {
        String token = jwtService.generateToken(account());
        assertThat(token).isNotBlank();
        assertThat(jwtService.extractUsername(token)).isEqualTo("superadmin");
    }

    @Test
    void acceptsTokenForMatchingPrincipal() {
        UserAccount account = account();
        String token = jwtService.generateToken(account);
        assertThat(jwtService.isValid(token, AppUserDetails.from(account))).isTrue();
    }

    @Test
    void rejectsTamperedToken() {
        UserAccount account = account();
        String token = jwtService.generateToken(account);
        assertThat(jwtService.isValid(token + "x", AppUserDetails.from(account))).isFalse();
    }

    @Test
    void rejectsTokenForAnotherUser() {
        String token = jwtService.generateToken(account());
        UserAccount other = account();
        other.setUsername("someone-else");
        assertThat(jwtService.isValid(token, AppUserDetails.from(other))).isFalse();
    }

    @Test
    void exposesConfiguredTtlInSeconds() {
        assertThat(jwtService.getTtlSeconds()).isEqualTo(1800L);
    }

    @Test
    void failsFastWhenSecretIsTooShort() {
        assertThatThrownBy(() -> new JwtService("too-short", 30))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void failsFastWhenTtlIsNotPositive() {
        assertThatThrownBy(() -> new JwtService(SECRET, 0))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_TTL_MINUTES");
    }

    private UserAccount account() {
        Role role = new Role();
        role.setId(1L);
        role.setCode("SUPER_ADMIN");
        role.setName("Super Admin");

        UserAccount account = new UserAccount();
        account.setId(1L);
        account.setUsername("superadmin");
        account.setEmail("superadmin@test.local");
        account.setFullName("Super Admin");
        account.setPasswordHash("irrelevant-hash");
        account.setRole(role);
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }
}
