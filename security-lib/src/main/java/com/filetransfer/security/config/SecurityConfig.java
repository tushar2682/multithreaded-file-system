package com.filetransfer.security.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.filetransfer.core.dto.ApiResponse;
import com.filetransfer.security.filter.ApiKeyAuthenticationFilter;
import com.filetransfer.security.filter.ApiKeyRegistry;
import com.filetransfer.security.filter.JwtAuthenticationFilter;
import com.filetransfer.security.jwt.JwtUtil;
import com.filetransfer.security.ratelimit.RateLimitService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Central Spring Security configuration for all services that import security-lib.
 *
 * Security model:
 * - Fully stateless (JWT / API key per request, no session cookies)
 * - Every unknown server gets blocked before touching any business logic
 * - CSRF disabled (stateless server-to-server API, no browser clients)
 * - All endpoints require authentication EXCEPT: /actuator/health, /api/v1/auth/**
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtUtil jwtUtil;
    private final RateLimitService rateLimitService;
    private final ApiKeyRegistry apiKeyRegistry;
    private final ObjectMapper objectMapper;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            // Stateless — no sessions
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            // Disable CSRF (server-to-server, no browser)
            .csrf(AbstractHttpConfigurer::disable)
            .cors(Customizer.withDefaults())
            // Disable form login + HTTP Basic (not relevant for S2S)
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            // Authorization rules
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers(
                    "/actuator/health",
                    "/actuator/info",
                    "/api/v1/auth/token"     // Token endpoint for initial JWT issuance
                ).permitAll()
                .requestMatchers("/actuator/**").hasRole("ADMIN")
                .requestMatchers("/api/v1/transfer/**").hasAnyRole("SENDER", "ADMIN")
                .requestMatchers("/api/v1/receive/file/**").hasAnyRole("AI_SERVICE", "RECEIVER", "ADMIN")
                .requestMatchers("/api/v1/receive/**").hasAnyRole("RECEIVER", "ADMIN")
                .requestMatchers("/api/v1/ai/**").hasAnyRole("ADMIN", "AI_SERVICE")
                .anyRequest().authenticated()
            )
            // Exception handling for unauthorized and forbidden
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) -> {
                    // Unwanted server with no valid credentials
                    response.setStatus(HttpStatus.UNAUTHORIZED.value());
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    objectMapper.writeValue(response.getWriter(),
                        ApiResponse.error(
                            "No valid authentication provided. Server identity required (JWT or API Key).",
                            "UNAUTHORIZED_SERVER"
                        )
                    );
                })
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    // Authenticated but insufficient role
                    response.setStatus(HttpStatus.FORBIDDEN.value());
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    objectMapper.writeValue(response.getWriter(),
                        ApiResponse.error(
                            "Access denied. Your server identity does not have the required role.",
                            "ACCESS_DENIED"
                        )
                    );
                })
            )
            // Custom filters: API Key → JWT (order matters; JWT wins if both present)
            .addFilterBefore(apiKeyAuthenticationFilter(),
                             UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(jwtAuthenticationFilter(),
                             UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter() {
        return new JwtAuthenticationFilter(jwtUtil, rateLimitService, objectMapper);
    }

    @Bean
    public ApiKeyAuthenticationFilter apiKeyAuthenticationFilter() {
        return new ApiKeyAuthenticationFilter(apiKeyRegistry, rateLimitService, objectMapper);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        // Allow the local frontend dev server
        config.setAllowedOrigins(List.of("http://localhost:5173", "http://localhost:3000"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "HEAD"));
        config.setAllowedHeaders(List.of(
            "Authorization",
            "Content-Type",
            "X-API-Key",
            "X-Requested-With",
            "Accept",
            "Origin"
        ));
        config.setExposedHeaders(List.of("Content-Type", "Authorization"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
