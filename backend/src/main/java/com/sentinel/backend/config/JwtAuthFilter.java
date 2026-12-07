package com.sentinel.backend.config;

import com.sentinel.backend.domain.AppUser;
import com.sentinel.backend.repo.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Reads "Authorization: Bearer <token>", loads the user and puts them on the request.
 * Deliberately not a @Component: Spring Boot would also register it as a plain servlet filter,
 * where it would run before Spring Security and its result would be thrown away.
 */
public class JwtAuthFilter extends OncePerRequestFilter {
    private final JwtService jwt;
    private final UserRepository users;

    public JwtAuthFilter(JwtService jwt, UserRepository users) {
        this.jwt = jwt;
        this.users = users;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String header = req.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                long id = jwt.userId(header.substring(7));
                AppUser u = users.findById(id).orElse(null);
                if (u != null && u.active) {
                    AuthUser principal = new AuthUser(u.id, u.email, u.fullName, u.role,
                            u.station != null ? u.station.id : null);
                    var auth = new UsernamePasswordAuthenticationToken(principal, null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + u.role.name())));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            } catch (Exception ignored) {
                // bad or expired token: the request continues unauthenticated and gets a 401
            }
        }
        chain.doFilter(req, res);
    }
}
