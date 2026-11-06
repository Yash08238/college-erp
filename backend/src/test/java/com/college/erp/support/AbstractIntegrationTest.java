package com.college.erp.support;

import com.college.erp.security.dto.LoginRequest;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.RoleRepository;
import com.college.erp.security.repository.UserAccountRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Base class for integration tests against a real PostgreSQL 16 container, so Flyway migrations,
 * constraints and the JPA mappings are exercised exactly as in production.
 *
 * <p>{@code disabledWithoutDocker = true} keeps the suite green on machines without Docker while
 * CI (which has Docker) always runs it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
public abstract class AbstractIntegrationTest {

    @Container
    protected static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("college_erp")
                    .withUsername("college_erp")
                    .withPassword("college_erp");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected UserAccountRepository userAccountRepository;

    @Autowired
    protected RoleRepository roleRepository;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    /** Creates an account directly through the repository for tests that need a non-admin caller. */
    protected UserAccount createAccount(String username, String roleCode, AccountStatus status) {
        Role role = roleRepository.findByCode(roleCode)
                .orElseThrow(() -> new IllegalStateException("Role " + roleCode + " is not seeded"));
        UserAccount account = new UserAccount();
        account.setUsername(username);
        account.setEmail(username + "@test.local");
        account.setFullName("Test " + username);
        account.setPasswordHash(passwordEncoder.encode("TestPassword123"));
        account.setRole(role);
        account.setStatus(status);
        return userAccountRepository.saveAndFlush(account);
    }

    /** Logs in the bootstrapped SUPER_ADMIN from application-test.yml. */
    protected String superAdminToken() throws Exception {
        return login("superadmin", "TestPassword123");
    }

    protected String login(String username, String password) throws Exception {
        String body = objectMapper.writeValueAsString(new LoginRequest(username, password));
        String response = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").path("accessToken").asText();
    }

    protected String bearer(String token) {
        return "Bearer " + token;
    }
}
