package com.vexil.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Slf4j
@Component
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    private final String expectedApiKey;

    public ApiKeyAuthenticationFilter(@Value("${app.sdk.api-key}") String expectedApiKey) {
        this.expectedApiKey = expectedApiKey;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String path = request.getRequestURI();
        // Only run for SDK endpoints
        if (path.startsWith("/api/v1/sdk")) {
            String requestApiKey = request.getHeader("X-API-Key");
            if (!StringUtils.hasText(requestApiKey)) {
                requestApiKey = request.getParameter("apiKey");
            }

            if (StringUtils.hasText(requestApiKey) && expectedApiKey.equals(requestApiKey)) {
                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                        "SDK_CLIENT", null, List.of(new SimpleGrantedAuthority("ROLE_SDK_CLIENT")));
                
                SecurityContextHolder.getContext().setAuthentication(authentication);
                log.debug("SDK client authenticated via API Key");
            } else {
                log.warn("Unauthorized SDK access attempt detected on URI: {}", path);
            }
        }

        filterChain.doFilter(request, response);
    }
}
