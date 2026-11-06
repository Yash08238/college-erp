package com.college.erp.config;

import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.RoleRepository;
import com.college.erp.security.repository.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first SUPER_ADMIN from environment variables so the system is usable without
 * shipping a password in the repository. Idempotent and a no-op when the variables are unset
 * (for example in a developer's first local run).
 */
@Component
public class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);
    private static final int MIN_PASSWORD_LENGTH = 8;

    private final UserAccountRepository userAccountRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.bootstrap.admin-username}")
    private String adminUsername;

    @Value("${app.bootstrap.admin-email}")
    private String adminEmail;

    @Value("${app.bootstrap.admin-password}")
    private String adminPassword;

    @Value("${app.bootstrap.admin-full-name}")
    private String adminFullName;

    public AdminSeeder(
            UserAccountRepository userAccountRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder) {
        this.userAccountRepository = userAccountRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (isBlank(adminEmail) || isBlank(adminPassword)) {
            log.warn("SUPER_ADMIN_EMAIL / SUPER_ADMIN_PASSWORD are not set; skipping SUPER_ADMIN bootstrap");
            return;
        }
        if (adminPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    "SUPER_ADMIN_PASSWORD must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        if (userAccountRepository.existsByUsernameIgnoreCase(adminUsername)) {
            log.info("SUPER_ADMIN account '{}' already exists; bootstrap skipped", adminUsername);
            return;
        }

        Role superAdmin = roleRepository.findByCode(RoleCode.SUPER_ADMIN.name())
                .orElseThrow(() -> new IllegalStateException(
                        "Role SUPER_ADMIN is missing. Flyway migrations must run before bootstrap."));

        UserAccount account = new UserAccount();
        account.setUsername(adminUsername);
        account.setEmail(adminEmail.trim().toLowerCase());
        account.setFullName(adminFullName);
        account.setPasswordHash(passwordEncoder.encode(adminPassword));
        account.setRole(superAdmin);
        account.setStatus(AccountStatus.ACTIVE);
        userAccountRepository.save(account);

        log.info("Bootstrapped SUPER_ADMIN account '{}'", adminUsername);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
