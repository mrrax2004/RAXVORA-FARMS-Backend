package com.dairyfarm.dto;

import com.dairyfarm.model.UserRole;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Set;
import java.util.UUID;
import java.time.Instant;

public final class AuthDtos {
    private AuthDtos() {}
    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record LoginResponse(String token, UserResponse user, String refreshToken, Instant refreshExpiresAt) {}
    public record RefreshRequest(String refreshToken) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record RefreshResponse(String token, String refreshToken, Instant refreshExpiresAt) {}
    public record UserResponse(UUID uuid, String username, String fullName, boolean active,
                               UUID farmUuid, Set<UserRole> roles) {}
}
