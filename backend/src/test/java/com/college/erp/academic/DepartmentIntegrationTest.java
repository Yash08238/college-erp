package com.college.erp.academic;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.college.erp.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class DepartmentIntegrationTest extends AbstractIntegrationTest {

    @Test
    void createsDepartmentAndNormalisesCode() throws Exception {
        String code = uniqueCode("CSE");

        mockMvc.perform(post("/api/v1/departments")
                        .header("Authorization", bearer(superAdminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code.toLowerCase() + "\",\"name\":\"Department " + code + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.code").value(code))
                .andExpect(jsonPath("$.data.active").value(true));
    }

    @Test
    void rejectsDuplicateCodeWith409() throws Exception {
        String code = uniqueCode("DUP");
        String token = superAdminToken();
        String body = "{\"code\":\"" + code + "\",\"name\":\"First " + code + "\"}";

        mockMvc.perform(post("/api/v1/departments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/departments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"name\":\"Second " + code + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));
    }

    @Test
    void rejectsBlankNameWith400AndFieldDetail() throws Exception {
        mockMvc.perform(post("/api/v1/departments")
                        .header("Authorization", bearer(superAdminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + uniqueCode("BAD") + "\",\"name\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details.name").exists());
    }

    @Test
    void listsDepartmentsWithSearchAndPagination() throws Exception {
        String code = uniqueCode("SEARCH");
        String token = superAdminToken();
        mockMvc.perform(post("/api/v1/departments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"name\":\"Searchable " + code + "\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/departments")
                        .header("Authorization", bearer(token))
                        .param("search", code)
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isArray())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].code").value(code));
    }

    @Test
    void rejectsUnknownSortFieldWith400() throws Exception {
        mockMvc.perform(get("/api/v1/departments")
                        .header("Authorization", bearer(superAdminToken()))
                        .param("sort", "passwordHash:desc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @Test
    void updatesAndDeactivatesDepartment() throws Exception {
        String code = uniqueCode("UPD");
        String token = superAdminToken();
        String created = mockMvc.perform(post("/api/v1/departments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"name\":\"Update " + code + "\"}"))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        long id = objectMapper.readTree(created).path("data").path("id").asLong();

        mockMvc.perform(put("/api/v1/departments/" + id)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"name\":\"Renamed " + code + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Renamed " + code));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/v1/departments/" + id)
                        .header("Authorization", bearer(token))
                        .param("active", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));
    }

    @Test
    void refusesToDeleteDepartmentThatStillHasPrograms() throws Exception {
        String code = uniqueCode("DEP");
        String token = superAdminToken();
        String created = mockMvc.perform(post("/api/v1/departments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"name\":\"Dependent " + code + "\"}"))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        long departmentId = objectMapper.readTree(created).path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/programs")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"departmentId\":" + departmentId + ",\"code\":\"" + uniqueCode("PRG")
                                + "\",\"name\":\"Program " + code + "\",\"degreeLevel\":\"UG\",\"durationYears\":4}"))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/v1/departments/" + departmentId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE_VIOLATION"))
                .andExpect(jsonPath("$.error.message").value(org.hamcrest.Matchers.containsString("deactivate")));
    }

    @Test
    void deletesUnreferencedDepartment() throws Exception {
        String code = uniqueCode("FREE");
        String token = superAdminToken();
        String created = mockMvc.perform(post("/api/v1/departments")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"name\":\"Free " + code + "\"}"))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        long id = objectMapper.readTree(created).path("data").path("id").asLong();

        mockMvc.perform(delete("/api/v1/departments/" + id).header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/v1/departments/" + id).header("Authorization", bearer(token)))
                .andExpect(status().isNotFound());
    }

    private static String uniqueCode(String prefix) {
        return (prefix + UUID.randomUUID().toString().substring(0, 6)).toUpperCase();
    }
}
