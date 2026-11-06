package com.college.erp.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** Server-side enforcement: the UI hiding a menu is never the control. */
class AuthorizationIntegrationTest extends AbstractIntegrationTest {

    @Test
    void unauthenticatedRequestIsRejected() throws Exception {
        mockMvc.perform(get("/api/v1/departments"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    void studentCannotCreateDepartment() throws Exception {
        UserAccount student = createAccount("authz.student", "STUDENT", AccountStatus.ACTIVE);
        String token = login(student.getUsername(), "TestPassword123");

        mockMvc.perform(post("/api/v1/departments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"AUTHZ\",\"name\":\"Authz Department\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void facultyCannotListUsers() throws Exception {
        UserAccount faculty = createAccount("authz.faculty", "FACULTY", AccountStatus.ACTIVE);
        String token = login(faculty.getUsername(), "TestPassword123");

        mockMvc.perform(get("/api/v1/users").header("Authorization", bearer(token)))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentMayReadAcademicStructure() throws Exception {
        UserAccount student = createAccount("reader.student", "STUDENT", AccountStatus.ACTIVE);
        String token = login(student.getUsername(), "TestPassword123");

        mockMvc.perform(get("/api/v1/departments").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isArray());
    }

    @Test
    void superAdminMayCreateDepartment() throws Exception {
        mockMvc.perform(post("/api/v1/departments")
                        .header("Authorization", bearer(superAdminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"AUTHZ-OK\",\"name\":\"Authorised Department\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value("AUTHZ-OK"));
    }
}
