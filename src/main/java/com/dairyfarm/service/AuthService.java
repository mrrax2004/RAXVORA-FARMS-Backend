package com.dairyfarm.service;

import com.dairyfarm.dto.AuthDtos;
import com.dairyfarm.exception.NotFoundException;
import com.dairyfarm.model.AppUser;
import com.dairyfarm.model.RefreshSession;
import com.dairyfarm.repository.RefreshSessionRepository;
import com.dairyfarm.repository.UserRepository;
import com.dairyfarm.security.JwtService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private static final long MAX_REFRESH_LIFETIME_MS = Duration.ofDays(180).toMillis();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AuthenticationManager authenticationManager;
    private final UserRepository users;
    private final RefreshSessionRepository sessions;
    private final JwtService jwtService;
    private final long refreshLifetimeMs;

    public AuthService(AuthenticationManager authenticationManager, UserRepository users,
                       RefreshSessionRepository sessions, JwtService jwtService,
                       @Value("${app.auth.refresh-expiration-ms:15552000000}") long refreshLifetimeMs) {
        this.authenticationManager = authenticationManager;
        this.users = users;
        this.sessions = sessions;
        this.jwtService = jwtService;
        if (refreshLifetimeMs < 1) throw new IllegalArgumentException("Refresh token lifetime must be greater than zero.");
        this.refreshLifetimeMs = Math.min(refreshLifetimeMs, MAX_REFRESH_LIFETIME_MS);
    }

    @Transactional
    public IssuedTokens login(AuthDtos.LoginRequest request) {
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(request.username(), request.password()));
        AppUser user = users.findByUsername(request.username())
                .filter(AppUser::isActive)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));

        Instant now = Instant.now();
        String refreshToken = newRefreshToken();
        RefreshSession session = new RefreshSession();
        session.setUser(user);
        session.setTokenHash(hash(refreshToken));
        session.setExpiresAt(now.plusMillis(refreshLifetimeMs));
        session.setLastUsedAt(now);
        session = sessions.saveAndFlush(session);

        return new IssuedTokens(jwtService.generate(user, session.getUuid()), refreshToken,
                session.getExpiresAt(), toResponse(user));
    }

    @Transactional
    public IssuedTokens refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) throw invalidRefreshToken();
        RefreshSession session = sessions
                .findByTokenHashAndRevokedAtIsNullAndExpiresAtAfter(hash(refreshToken), Instant.now())
                .filter(candidate -> candidate.getUser().isActive())
                .orElseThrow(AuthService::invalidRefreshToken);

        String nextRefreshToken = newRefreshToken();
        session.setTokenHash(hash(nextRefreshToken));
        session.setLastUsedAt(Instant.now());
        AppUser user = session.getUser();
        return new IssuedTokens(jwtService.generate(user, session.getUuid()), nextRefreshToken,
                session.getExpiresAt(), toResponse(user));
    }

    @Transactional(readOnly = true)
    public AuthDtos.UserResponse me(String username) {
        return users.findByUsername(username).map(AuthService::toResponse)
                .orElseThrow(() -> new NotFoundException("User not found."));
    }

    @Transactional
    public void logout(String username, UUID sessionId) {
        if (sessionId == null) return;
        sessions.findForLogout(sessionId, username).ifPresent(session -> {
            if (session.getRevokedAt() == null) session.setRevokedAt(Instant.now());
        });
    }

    private static String newRefreshToken() {
        byte[] bytes = new byte[48];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable.", e);
        }
    }

    private static BadCredentialsException invalidRefreshToken() {
        return new BadCredentialsException("Refresh token is invalid, expired or revoked.");
    }

    public static AuthDtos.UserResponse toResponse(AppUser user) {
        return new AuthDtos.UserResponse(user.getUuid(), user.getUsername(), user.getFullName(), user.isActive(),
                user.getFarm() == null ? null : user.getFarm().getUuid(),
                user.getRoles().stream().map(role -> role.getName()).collect(Collectors.toSet()));
    }

    public record IssuedTokens(String accessToken, String refreshToken, Instant refreshExpiresAt,
                               AuthDtos.UserResponse user) {}
}
