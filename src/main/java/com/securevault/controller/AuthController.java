package com.securevault.controller;

import com.securevault.dto.request.LoginRequest;
import com.securevault.dto.request.RegisterRequest;
import com.securevault.dto.response.ApiResponse;
import com.securevault.dto.response.AuthResponse;
import com.securevault.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Authentication endpoints — publicly accessible, no JWT required.
 *
 * <ul>
 *   <li>{@code POST /api/auth/register} — create a new account</li>
 *   <li>{@code POST /api/auth/login}    — authenticate and receive a JWT</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Register and login to obtain a JWT token")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @Operation(
        summary = "Register a new user",
        description = "Creates a new SecureVault account and returns a JWT token immediately."
    )
    public ResponseEntity<ApiResponse<AuthResponse>> register(
            @Valid @RequestBody RegisterRequest request) {

        AuthResponse response = authService.register(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Account created successfully. Welcome to SecureVault!", response));
    }

    @PostMapping("/login")
    @Operation(
        summary = "Login",
        description = "Authenticates with username/email and password. Returns a JWT Bearer token."
    )
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request) {

        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.ok("Login successful.", response));
    }
}
