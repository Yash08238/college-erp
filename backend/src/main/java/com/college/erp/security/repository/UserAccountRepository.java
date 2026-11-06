package com.college.erp.security.repository;

import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.UserAccount;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserAccountRepository
        extends JpaRepository<UserAccount, Long>, JpaSpecificationExecutor<UserAccount> {

    Optional<UserAccount> findByUsernameIgnoreCase(String username);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByUsernameIgnoreCaseAndIdNot(String username, Long id);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    /**
     * Written as JPQL so the nested {@code role.code} path is explicit rather than relying on
     * derived-query camel-case splitting.
     */
    @Query("select count(u) > 0 from UserAccount u where u.role.code = :roleCode and u.status = :status")
    boolean existsByRoleCodeAndStatus(@Param("roleCode") String roleCode, @Param("status") AccountStatus status);

    @Query("select count(u) from UserAccount u where u.role.code = :roleCode and u.status = :status")
    long countByRoleCodeAndStatus(@Param("roleCode") String roleCode, @Param("status") AccountStatus status);
}
