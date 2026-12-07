package com.dairyfarm.security;

import com.dairyfarm.repository.RefreshSessionRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final RefreshSessionRepository sessions;
    public JwtAuthenticationFilter(JwtService jwtService, RefreshSessionRepository sessions) {
        this.jwtService = jwtService;
        this.sessions = sessions;
    }
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                String token = header.substring(7);
                String username = jwtService.username(token);
                sessions.findActiveSession(jwtService.sessionId(token), Instant.now())
                        .map(com.dairyfarm.model.RefreshSession::getUser)
                        .filter(com.dairyfarm.model.AppUser::isActive)
                        .filter(user -> user.getUsername().equals(username))
                        .filter(user -> user.getTokenVersion() == jwtService.tokenVersion(token))
                        .ifPresent(user -> {
                    var authorities = user.getRoles().stream()
                            .map(role -> new SimpleGrantedAuthority("ROLE_" + role.getName().name())).toList();
                    var authentication = new UsernamePasswordAuthenticationToken(username, null, authorities);
                    authentication.setDetails(jwtService.sessionId(token));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                });
            } catch (io.jsonwebtoken.JwtException | IllegalArgumentException ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
