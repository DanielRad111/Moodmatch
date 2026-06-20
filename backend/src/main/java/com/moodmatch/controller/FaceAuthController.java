package com.moodmatch.controller;

import com.moodmatch.dto.AuthResponse;
import com.moodmatch.dto.FaceAuthRequest;
import com.moodmatch.security.UserPrincipal;
import com.moodmatch.service.FaceAuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth/face")
@RequiredArgsConstructor
@Tag(name = "Face Authentication", description = "Biometric face registration and login endpoints")
public class FaceAuthController {

    private final FaceAuthService faceAuthService;

    /**
     * Registers (or updates) the caller's face embedding.
     * Requires a valid JWT – the user must already be logged in via password first.
     */
    @PostMapping("/register")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Register face for the authenticated user")
    public ResponseEntity<AuthResponse> registerFace(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody FaceAuthRequest request) {

        AuthResponse response = faceAuthService.registerFace(principal.getId(), request);
        return ResponseEntity.ok(response);
    }

    /**
     * Authenticates via face only – no password required.
     * Returns a JWT pair on success.
     */
    @PostMapping("/login")
    @Operation(summary = "Log in with face (no password)")
    public ResponseEntity<AuthResponse> loginFace(
            @Valid @RequestBody FaceAuthRequest request) {

        AuthResponse response = faceAuthService.loginFace(request);
        return ResponseEntity.ok(response);
    }

    /**
     * Deletes the caller's stored face embedding (biometric data erasure).
     * Requires a valid JWT.
     */
    @DeleteMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Delete the authenticated user's registered face")
    public ResponseEntity<Void> deleteFace(@AuthenticationPrincipal UserPrincipal principal) {
        faceAuthService.deleteFace(principal.getId());
        return ResponseEntity.noContent().build();
    }
}
