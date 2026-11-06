package com.college.erp.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.dto.LoginRequest;
import com.college.erp.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class AuthIntegrationTest extends AbstractIntegrationTest {

    @Test
    void bootstrappedSuperAdminCanLogIn() throws Exception {
        String body = objectMapper.writeValueAsString(new LoginRequest("superadmin", "TestPassword123"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.user.role").value("SUPER_ADMIN"))
                .andExpect(jsonPath("$.data.user.passwordHash").doesNotExist());
    }

    @Test
    void wrongPasswordIsRejectedWith401AndNoToken() throws Exception {
        String body = objectMapper.writeValueAsString(new LoginRequest("superadmin", "WrongPassword1"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void deactivatedAccountCannotLogIn() throws Exception {
        createAccount("deactivated.student", "STUDENT", AccountStatus.INACTIVE);
        String body = objectMapper.writeValueAsString(new LoginRequest("deactivated.student", "TestPassword123"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("ACCOUNT_DISABLED"));
    }

    @Test
    void loginRejectsBlankCredentialsWith400() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details.username").exists())
                .andExpect(jsonPath("$.error.details.password").exists());
    }

    @Test
    void meRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    void meReturnsTheAuthenticatedAccount() throws Exception {
        UserAccount account = createAccount("profile.faculty", "FACULTY", AccountStatus.ACTIVE);
        String token = login(account.getUsername(), "TestPassword123");

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("profile.faculty"))
                .andExpect(jsonPath("$.data.role").value("FACULTY"));
    }

    @Test
    void deactivatedAccountTokenStopsWorking() throws Exception {
        UserAccount account = createAccount("revoked.faculty", "FACULTY", AccountStatus.ACTIVE);
        String token = login(account.getUsername(), "TestPassword123");

        account.setStatus(AccountStatus.INACTIVE);
        userAccountRepository.saveAndFlush(account);

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized());
    }
}
