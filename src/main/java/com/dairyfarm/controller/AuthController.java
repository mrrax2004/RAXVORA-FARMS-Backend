package com.dairyfarm.controller;

import com.dairyfarm.dto.AuthDtos;
import com.dairyfarm.service.AuthService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final String REFRESH_COOKIE = "raxvora_refresh";
    private final AuthService auth;
    private final boolean secureCookie;
    private final String sameSite;
    public AuthController(AuthService auth,
                          @Value("${app.auth.refresh-cookie-secure:false}") boolean secureCookie,
                          @Value("${app.auth.refresh-cookie-same-site:Lax}") String sameSite) {
        this.auth = auth;
        this.secureCookie = secureCookie;
        if (!java.util.Set.of("Lax", "Strict", "None").contains(sameSite)) {
            throw new IllegalArgumentException("Refresh-cookie SameSite must be Lax, Strict or None.");
        }
        if ("None".equals(sameSite) && !secureCookie) {
            throw new IllegalArgumentException("SameSite=None refresh cookies require Secure.");
        }
        this.sameSite = sameSite;
    }
    @PostMapping("/login")
    public ResponseEntity<AuthDtos.LoginResponse> login(@Valid @RequestBody AuthDtos.LoginRequest request,
            @RequestHeader(value = "X-Client-Type", defaultValue = "web") String clientType,
            HttpServletResponse response) {
        AuthService.IssuedTokens tokens = auth.login(request);
        boolean mobile = "mobile".equalsIgnoreCase(clientType);
        if (!mobile) response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie(tokens.refreshToken(), tokens.refreshExpiresAt()));
        return ResponseEntity.ok(new AuthDtos.LoginResponse(tokens.accessToken(), tokens.user(),
                mobile ? tokens.refreshToken() : null, tokens.refreshExpiresAt()));
    }
    @PostMapping("/refresh")
    public ResponseEntity<AuthDtos.RefreshResponse> refresh(
            @RequestBody(required = false) AuthDtos.RefreshRequest request,
            @RequestHeader(value = "X-Client-Type", defaultValue = "web") String clientType,
            @CookieValue(name = REFRESH_COOKIE, required = false) String cookieToken,
            HttpServletResponse response) {
        boolean mobile = "mobile".equalsIgnoreCase(clientType);
        String suppliedToken = mobile ? request == null ? null : request.refreshToken() : cookieToken;
        AuthService.IssuedTokens tokens = auth.refresh(suppliedToken);
        if (!mobile) response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie(tokens.refreshToken(), tokens.refreshExpiresAt()));
        return ResponseEntity.ok(new AuthDtos.RefreshResponse(tokens.accessToken(),
                mobile ? tokens.refreshToken() : null, tokens.refreshExpiresAt()));
    }
    @GetMapping("/me")
    public AuthDtos.UserResponse me(Principal principal) { return auth.me(principal.getName()); }
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(Principal principal, Authentication authentication,
                                       HttpServletResponse response) {
        Object details = authentication.getDetails();
        auth.logout(principal.getName(), details instanceof UUID id ? id : null);
        response.addHeader(HttpHeaders.SET_COOKIE, expiredRefreshCookie());
        return ResponseEntity.noContent().build();
    }
    @GetMapping("/alive")
    public String alive() {
    	System.out.println("Frontend alive check");
		return "Backend is alive!";
	}

    private String refreshCookie(String token, Instant expiresAt) {
        Duration maxAge = Duration.between(Instant.now(), expiresAt);
        return ResponseCookie.from(REFRESH_COOKIE, token).httpOnly(true).secure(secureCookie)
                .sameSite(sameSite).path("/api/auth").maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge)
                .build().toString();
    }

    private String expiredRefreshCookie() {
        return ResponseCookie.from(REFRESH_COOKIE, "").httpOnly(true).secure(secureCookie)
                .sameSite(sameSite).path("/api/auth").maxAge(Duration.ZERO).build().toString();
    }
}
