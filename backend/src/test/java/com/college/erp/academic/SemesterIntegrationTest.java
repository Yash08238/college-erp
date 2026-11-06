package com.college.erp.academic;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.college.erp.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** Nested-resource CRUD plus the dependency-ordering invariant on the course above it. */
class SemesterIntegrationTest extends AbstractIntegrationTest {

    @Test
    void semestersRequireTheCourseChainAndReleaseItOnDelete() throws Exception {
        String token = superAdminToken();
        String code = uniqueCode();

        long departmentId = create(
                token, "/api/v1/departments",
                "{\"code\":\"" + code + "\",\"name\":\"Department " + code + "\"}");
        long programId = create(
                token, "/api/v1/programs",
                "{\"departmentId\":" + departmentId + ",\"code\":\"" + code + "-P\",\"name\":\"Program "
                        + code + "\",\"degreeLevel\":\"UG\",\"durationYears\":4}");
        long courseId = create(
                token, "/api/v1/courses",
                "{\"programId\":" + programId + ",\"code\":\"" + code + "-C\",\"name\":\"Course "
                        + code + "\",\"semesterCount\":8}");

        String semesterOne = mockMvc.perform(post("/api/v1/semesters")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courseId\":" + courseId + ",\"number\":1,\"name\":\"Semester One\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.courseId").value(courseId))
                .andExpect(jsonPath("$.data.courseCode").value(code + "-C"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        long semesterOneId = objectMapper.readTree(semesterOne).path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/semesters")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courseId\":" + courseId + ",\"number\":2,\"name\":\"Semester Two\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/semesters")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courseId\":" + courseId + ",\"number\":1,\"name\":\"Duplicate One\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));

        mockMvc.perform(post("/api/v1/semesters")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courseId\":" + courseId + ",\"number\":3,\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.name").exists());

        mockMvc.perform(get("/api/v1/semesters")
                        .header("Authorization", bearer(token))
                        .param("courseId", String.valueOf(courseId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        // Deleting a semester frees the course; the course is only deletable once empty.
        mockMvc.perform(delete("/api/v1/courses/" + courseId).header("Authorization", bearer(token)))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/v1/semesters/" + semesterOneId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/semesters")
                        .header("Authorization", bearer(token))
                        .param("courseId", String.valueOf(courseId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    private long create(String token, String path, String body) throws Exception {
        String response = mockMvc.perform(post(path)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private static String uniqueCode() {
        return UUID.randomUUID().toString().substring(0, 10).toUpperCase();
    }
}
