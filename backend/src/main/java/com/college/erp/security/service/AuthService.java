package com.college.erp.security.service;

import com.college.erp.common.exception.AccountDisabledException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.security.AppUserDetails;
import com.college.erp.security.JwtService;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.dto.LoginRequest;
import com.college.erp.security.dto.LoginResponse;
import com.college.erp.security.dto.UserResponse;
import com.college.erp.security.repository.UserAccountRepository;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserAccountRepository userAccountRepository;

    public AuthService(
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            UserAccountRepository userAccountRepository) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.userAccountRepository = userAccountRepository;
    }

    /**
     * @throws AccountDisabledException when the credentials are correct but the account is inactive
     * @throws org.springframework.security.authentication.BadCredentialsException otherwise
     */
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.username(), request.password()));
            AppUserDetails principal = (AppUserDetails) authentication.getPrincipal();
            UserAccount account = userAccountRepository.findById(principal.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("User", principal.getId()));
            String token = jwtService.generateToken(account);
            return new LoginResponse(token, "Bearer", jwtService.getTtlSeconds(), UserResponse.from(account));
        } catch (DisabledException ex) {
            throw new AccountDisabledException();
        }
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser(AppUserDetails principal) {
        UserAccount account = userAccountRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User", principal.getId()));
        return UserResponse.from(account);
    }
}
