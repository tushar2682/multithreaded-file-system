package com.filetransfer.security.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.filetransfer.core.dto.ApiResponse;
import com.filetransfer.security.jwt.JwtUtil;
import com.filetransfer.security.jwt.JwtValidationException;
import com.filetransfer.security.ratelimit.RateLimitService;
import io.jsonwebtoken.Claims;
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
import java.util.stream.Collectors;

/**
 * JWT Authentication Filter for server-to-server communication.
 *
 * Chain of responsibility:
 * 1. Extract Bearer token from Authorization header
 * 2. Validate JWT signature, expiry, issuer
 * 3. Check per-server rate limit (Bucket4j via Redis)
 * 4. Set SecurityContext with server identity and roles
 *
 * Any unwanted or unauthorized server is immediately rejected with a
 * structured JSON error — never passes to business logic.
 */
@Slf4j
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final RateLimitService rateLimitService;
    private final ObjectMapper objectMapper;

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String AUTH_HEADER = "Authorization";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        // Skip for CORS preflight
        if (request.getMethod().equalsIgnoreCase("OPTIONS")) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = getClientIp(request);
        String token = extractToken(request);

        if (!StringUtils.hasText(token)) {
            // No JWT — let API Key filter or mTLS filter handle it
            filterChain.doFilter(request, response);
            return;
        }

        // Validate JWT
        Claims claims;
        try {
            claims = jwtUtil.validateAndExtractClaims(token);
        } catch (JwtValidationException ex) {
            log.warn("[SECURITY] JWT validation FAILED from IP={} uri={} reason={}",
                    clientIp, request.getRequestURI(), ex.getErrorCode());
            writeErrorResponse(response, HttpStatus.UNAUTHORIZED,
                    "JWT_" + ex.getErrorCode(), ex.getMessage());
            return;
        }

        String serviceId = claims.getSubject();

        // Rate limiter check per authenticated server
        if (!rateLimitService.tryConsume(serviceId)) {
            log.warn("[SECURITY] RATE LIMIT EXCEEDED for server={} IP={}", serviceId, clientIp);
            writeErrorResponse(response, HttpStatus.TOO_MANY_REQUESTS,
                    "RATE_LIMIT_EXCEEDED",
                    "Too many requests from server: " + serviceId + ". Slow down.");
            return;
        }

        // Set authentication context
        @SuppressWarnings("unchecked")
        List<String> roles = (List<String>) claims.get("roles");
        List<SimpleGrantedAuthority> authorities = roles == null ? List.of()
                : roles.stream().map(SimpleGrantedAuthority::new).collect(Collectors.toList());

        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(serviceId, null, authorities);
        auth.setDetails(request);
        SecurityContextHolder.getContext().setAuthentication(auth);

        log.debug("[SECURITY] JWT authenticated: server={} roles={} IP={}", serviceId, roles, clientIp);
        filterChain.doFilter(request, response);
    }

    private String extractToken(HttpServletRequest request) {
        String header = request.getHeader(AUTH_HEADER);
        if (StringUtils.hasText(header) && header.startsWith(BEARER_PREFIX)) {
            return header.substring(BEARER_PREFIX.length()).trim();
        }
        return null;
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
        ApiResponse<?> body = ApiResponse.error(message, errorCode);
        objectMapper.writeValue(response.getWriter(), body);
    }
}
