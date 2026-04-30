package com.filetransfer.security.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.filetransfer.core.dto.ApiResponse;
import com.filetransfer.security.ratelimit.RateLimitService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Set;

/**
 * API Key authentication filter.
 *
 * Reads header: X-API-Key
 * Validates against a known set of approved server API keys stored in Redis.
 *
 * Only runs if JWT context is NOT already set.
 * Unknown API keys are immediately rejected with 403 Forbidden.
 */
@Slf4j
@RequiredArgsConstructor
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    private final ApiKeyRegistry apiKeyRegistry;
    private final RateLimitService rateLimitService;
    private final ObjectMapper objectMapper;

    private static final String API_KEY_HEADER = "X-API-Key";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        // Skip for CORS preflight
        if (request.getMethod().equalsIgnoreCase("OPTIONS")) {
            filterChain.doFilter(request, response);
            return;
        }

        // Skip if already authenticated by JWT
        if (SecurityContextHolder.getContext().getAuthentication() != null &&
                SecurityContextHolder.getContext().getAuthentication().isAuthenticated()) {
            filterChain.doFilter(request, response);
            return;
        }

        String apiKey = request.getHeader(API_KEY_HEADER);
        if (!StringUtils.hasText(apiKey)) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = getClientIp(request);
        ApiKeyRegistry.ServerInfo serverInfo = apiKeyRegistry.lookup(apiKey);

        if (serverInfo == null) {
            log.warn("[SECURITY] UNKNOWN API KEY from IP={} uri={}", clientIp, request.getRequestURI());
            writeErrorResponse(response, HttpStatus.FORBIDDEN,
                    "UNKNOWN_API_KEY",
                    "The provided API key is not recognized. Access denied.");
            return;
        }

        // Rate limit per API key server
        if (!rateLimitService.tryConsume(serverInfo.serverId())) {
            log.warn("[SECURITY] RATE LIMIT exceeded for API key server={} IP={}", serverInfo.serverId(), clientIp);
            writeErrorResponse(response, HttpStatus.TOO_MANY_REQUESTS,
                    "RATE_LIMIT_EXCEEDED", "Rate limit exceeded for API key: " + serverInfo.serverId());
            return;
        }

        List<SimpleGrantedAuthority> authorities =
                serverInfo.roles().stream().map(SimpleGrantedAuthority::new).toList();

        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(serverInfo.serverId(), null, authorities);
        auth.setDetails(request);
        SecurityContextHolder.getContext().setAuthentication(auth);

        log.debug("[SECURITY] API Key authenticated: server={} IP={}", serverInfo.serverId(), clientIp);
        filterChain.doFilter(request, response);
    }

    private String getClientIp(HttpServletRequest request) {
        String xfwd = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(xfwd)) return xfwd.split(",")[0].trim();
        return request.getRemoteAddr();
    }

    private void writeErrorResponse(HttpServletResponse response,
                                     HttpStatus status, String errorCode,
                                     String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), ApiResponse.error(message, errorCode));
    }
}
