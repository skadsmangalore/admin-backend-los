package com.los.security;


import com.los.authRepository.AdminAccountRepository;
import com.los.audit.AuditRequestInterceptor;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final AdminAccountRepository adminAccountRepository;

    public JwtAuthenticationFilter(JwtService jwtService, AdminAccountRepository adminAccountRepository) {
        this.jwtService = jwtService;
        this.adminAccountRepository = adminAccountRepository;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return path.startsWith("/api/auth/")
                || path.startsWith("/api/customer-onboarding/password-setup/");
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,@NonNull FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");

        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);

            if(jwtService.isValid(token)){
                Claims claims = jwtService.parseClaims(token);
                String subject = claims.getSubject();
                String userType = claims.get("userType", String.class);

                boolean stillValid = false;
                String role = null;

                if ("ADMIN".equals(userType)) {
                    var adminOpt = adminAccountRepository.findById(subject);
                    if (adminOpt.isPresent()) {
                        stillValid = true;
                        role = "ADMIN";
                        request.setAttribute(AuditRequestInterceptor.AUTH_ACTOR_NAME, adminOpt.get().getEmail());
                    }
                }
                // else if ("CUSTOMER".equals(userType)) { ... }
                // else if ("BRANCH".equals(userType)) { ... }


                if (stillValid) {
                    var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role));
                    var authentication =
                            new UsernamePasswordAuthenticationToken(subject, null, authorities);
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }



            }



        }
        filterChain.doFilter(request, response);
    }
}
