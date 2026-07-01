package com.vexil.controller;

import com.vexil.dto.LoginRequest;
import com.vexil.dto.LoginResponse;
import com.vexil.model.User;
import com.vexil.model.UserRole;
import com.vexil.repository.UserRepository;
import com.vexil.util.JwtUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        User user = userRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> new BadCredentialsException("Invalid username or password"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BadCredentialsException("Invalid username or password");
        }

        String token = jwtUtils.generateToken(user.getUsername(), user.getRole().name());
        log.info("User [{}] logged in successfully", user.getUsername());
        
        return ResponseEntity.ok(new LoginResponse(token, user.getUsername(), user.getRole().name()));
    }

    /**
     * Seeds initial dashboard accounts (Admin and Operator) if no users exist.
     * Helpful for cold deployment or initial docker setup.
     */
    @PostMapping("/bootstrap")
    public ResponseEntity<Map<String, String>> bootstrap() {
        if (userRepository.count() > 0) {
            return ResponseEntity.badRequest().body(Map.of("message", "Database is already bootstrapped."));
        }

        User admin = User.builder()
                .username("admin")
                .password(passwordEncoder.encode("admin123"))
                .role(UserRole.ROLE_ADMIN)
                .build();

        User operator = User.builder()
                .username("operator")
                .password(passwordEncoder.encode("operator123"))
                .role(UserRole.ROLE_OPERATOR)
                .build();

        userRepository.save(admin);
        userRepository.save(operator);

        log.info("System bootstrapped. Initial admin and operator accounts created.");
        return ResponseEntity.ok(Map.of(
                "message", "Successfully bootstrapped system accounts.",
                "admin", "Username: admin, Password: admin123",
                "operator", "Username: operator, Password: operator123"
        ));
    }
}
