package com.gather.backend.auth.dto;

import com.gather.backend.auth.UserRole;

public record AuthResponse(String accessToken, UserRole role) {
}
