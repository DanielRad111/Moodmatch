package com.moodmatch.controller;

import com.moodmatch.dto.RecommendationResponse;
import com.moodmatch.enums.RecommendationFeedback;
import com.moodmatch.enums.RecommendationType;
import com.moodmatch.security.UserPrincipal;
import com.moodmatch.service.RecommendationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/recommendations")
@RequiredArgsConstructor
@Tag(name = "Recommendations", description = "Music and movie recommendations")
public class RecommendationController {

    private final RecommendationService recommendationService;

    @PostMapping("/generate/{emotionRecordId}")
    @Operation(summary = "Generate recommendations based on an emotion record")
    public ResponseEntity<List<RecommendationResponse>> generate(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long emotionRecordId) {
        return ResponseEntity.ok(
                recommendationService.generateRecommendations(principal.getId(), emotionRecordId));
    }

    @PutMapping("/{id}/feedback")
    @Operation(summary = "Submit feedback (LIKED/DISLIKED) for a recommendation")
    public ResponseEntity<RecommendationResponse> submitFeedback(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @RequestBody Map<String, String> body) {
        RecommendationFeedback feedback = RecommendationFeedback.valueOf(body.get("feedback").toUpperCase());
        return ResponseEntity.ok(
                recommendationService.submitFeedback(principal.getId(), id, feedback));
    }

    @GetMapping("/history")
    @Operation(summary = "Get recommendation history")
    public ResponseEntity<Page<RecommendationResponse>> getHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) RecommendationType type,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(
                recommendationService.getHistory(principal.getId(), type, pageable));
    }
}
