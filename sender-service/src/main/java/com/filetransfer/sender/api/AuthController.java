package com.filetransfer.sender.api;

import com.filetransfer.core.dto.ApiResponse;
import com.filetransfer.security.jwt.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Issues JWT tokens to known services.
 * In production, back this with a service registry / Vault.
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final JwtUtil jwtUtil;

    // In production: validate against DB/Vault, not hardcoded
    private static final Map<String, String> knownServices = Map.of(
        "sender-service", "sender-secret-change-me",
        "receiver-service", "receiver-secret-change-me",
        "ai-engine", "ai-secret-change-me"
    );

    @PostMapping("/token")
    public ResponseEntity<ApiResponse<Map<String, String>>> issueToken(@RequestBody TokenRequest request) {
        String expectedSecret = knownServices.get(request.clientId());
        if (expectedSecret == null || !expectedSecret.equals(request.secret())) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error("Unknown or invalid service credentials", "UNKNOWN_SERVICE"));
        }

        List<String> roles = switch (request.clientId()) {
            case "sender-service" -> List.of("ROLE_SENDER");
            case "receiver-service" -> List.of("ROLE_RECEIVER");
            case "ai-engine" -> List.of("ROLE_AI_SERVICE");
            default -> List.of();
        };

        String token = jwtUtil.generateToken(request.clientId(), roles);
        return ResponseEntity.ok(ApiResponse.success("Token issued",
                Map.of("token", token, "serviceId", request.clientId())));
    }

    public record TokenRequest(String clientId, String secret) {}
}
