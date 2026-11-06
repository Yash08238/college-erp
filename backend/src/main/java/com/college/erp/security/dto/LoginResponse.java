package com.college.erp.security.dto;

public record LoginResponse(String accessToken, String tokenType, long expiresInSeconds, UserResponse user) {
}
