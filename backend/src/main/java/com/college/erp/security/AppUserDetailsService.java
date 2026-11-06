package com.college.erp.security;

import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads accounts by username. Deactivated accounts are still returned (with {@code enabled=false})
 * so the authentication provider can reject them with a precise error instead of a generic 401.
 */
@Service
public class AppUserDetailsService implements UserDetailsService {

    private final UserAccountRepository userAccountRepository;

    public AppUserDetailsService(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        UserAccount account = userAccountRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new UsernameNotFoundException("No account for username '" + username + "'"));
        return AppUserDetails.from(account);
    }

    @Transactional(readOnly = true)
    public boolean hasActiveAccounts(String roleCode) {
        return userAccountRepository.existsByRoleCodeAndStatus(roleCode, AccountStatus.ACTIVE);
    }
}
