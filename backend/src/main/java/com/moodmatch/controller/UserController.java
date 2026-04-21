package com.moodmatch.controller;

import com.moodmatch.dto.UserPreferenceRequest;
import com.moodmatch.dto.UserResponse;
import com.moodmatch.entity.UserPreference;
import com.moodmatch.security.UserPrincipal;
import com.moodmatch.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Tag(name = "Users", description = "User profile and preferences")
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    @Operation(summary = "Get current user's profile")
    public ResponseEntity<UserResponse> getCurrentUser(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(userService.getCurrentUser(principal.getId()));
    }

    @PutMapping("/me")
    @Operation(summary = "Update current user's profile")
    public ResponseEntity<UserResponse> updateProfile(@AuthenticationPrincipal UserPrincipal principal,
            @RequestBody UserResponse request) {
        return ResponseEntity.ok(userService.updateProfile(principal.getId(), request));
    }

    @GetMapping("/me/preferences")
    @Operation(summary = "Get current user's preferences")
    public ResponseEntity<UserPreference> getPreferences(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(userService.getPreferences(principal.getId()));
    }

    @PutMapping("/me/preferences")
    @Operation(summary = "Update current user's preferences")
    public ResponseEntity<UserPreference> updatePreferences(@AuthenticationPrincipal UserPrincipal principal,
            @RequestBody UserPreferenceRequest request) {
        return ResponseEntity.ok(userService.updatePreferences(principal.getId(), request));
    }
}
