package com.college.erp.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.college.erp.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class UserAdminIntegrationTest extends AbstractIntegrationTest {

    @Test
    void createsListsUpdatesAndDeletesAccount() throws Exception {
        String token = superAdminToken();
        String username = "api.user." + suffix();
        String body = """
                {"username":"%s","email":"%s@test.local","password":"Secret12345",
                 "fullName":"API User","role":"ACCOUNTS_STAFF"}
                """.formatted(username, username);

        String created = mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.role").value("ACCOUNTS_STAFF"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        long id = objectMapper.readTree(created).path("data").path("id").asLong();

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", bearer(token))
                        .param("search", username))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        mockMvc.perform(put("/api/v1/users/" + id)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + username + "@test.local\",\"fullName\":\"Renamed User\","
                                + "\"role\":\"ADMISSION_OFFICER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Renamed User"))
                .andExpect(jsonPath("$.data.role").value("ADMISSION_OFFICER"));

        mockMvc.perform(delete("/api/v1/users/" + id).header("Authorization", bearer(token)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/users/" + id).header("Authorization", bearer(token)))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsDuplicateUsernameWith409() throws Exception {
        String token = superAdminToken();
        String username = "duplicate." + suffix();
        String body = """
                {"username":"%s","email":"%s@test.local","password":"Secret12345",
                 "fullName":"Duplicate User","role":"STUDENT"}
                """.formatted(username, username);

        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("Duplicate User", "Duplicate User Two")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));
    }

    @Test
    void deactivatedAccountLosesAccessAndCannotLogIn() throws Exception {
        String token = superAdminToken();
        String username = "toggle." + suffix();
        String created = mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","email":"%s@test.local","password":"Secret12345",
                                 "fullName":"Toggle User","role":"FACULTY"}
                                """.formatted(username, username)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        long id = objectMapper.readTree(created).path("data").path("id").asLong();

        String userToken = login(username, "Secret12345");

        mockMvc.perform(patch("/api/v1/users/" + id + "/status")
                        .header("Authorization", bearer(token))
                        .param("active", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("INACTIVE"));

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(userToken)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"Secret12345\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("ACCOUNT_DISABLED"));
    }

    @Test
    void adminResetPasswordTakesEffect() throws Exception {
        String token = superAdminToken();
        String username = "reset." + suffix();
        String created = mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","email":"%s@test.local","password":"Secret12345",
                                 "fullName":"Reset User","role":"STUDENT"}
                                """.formatted(username, username)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        long id = objectMapper.readTree(created).path("data").path("id").asLong();

        mockMvc.perform(patch("/api/v1/users/" + id + "/password")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"BrandNewPass1\"}"))
                .andExpect(status().isOk());

        assertThat(login(username, "BrandNewPass1")).isNotBlank();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"Secret12345\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cannotDeactivateOwnAccount() throws Exception {
        String token = superAdminToken();
        String body = """
                {"username":"self.%s","email":"self.%s@test.local","password":"Secret12345",
                 "fullName":"Self Admin","role":"SUPER_ADMIN"}
                """.formatted(suffix(), suffix());

        mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        String me = mockMvc.perform(get("/api/v1/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        long myId = objectMapper.readTree(me).path("data").path("id").asLong();

        mockMvc.perform(patch("/api/v1/users/" + myId + "/status")
                        .header("Authorization", bearer(token))
                        .param("active", "false"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE_VIOLATION"));
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
