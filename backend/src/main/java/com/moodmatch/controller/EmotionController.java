package com.moodmatch.controller;

import com.moodmatch.dto.EmotionResponse;
import com.moodmatch.enums.Emotion;
import com.moodmatch.security.UserPrincipal;
import com.moodmatch.service.EmotionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/api/emotions")
@RequiredArgsConstructor
@Tag(name = "Emotions", description = "Emotion recognition and history")
public class EmotionController {

    private final EmotionService emotionService;

    @PostMapping(value = "/recognize", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Recognize emotion from an uploaded image")
    public ResponseEntity<EmotionResponse> recognizeEmotion(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.ok(emotionService.recognizeEmotion(principal.getId(), file));
    }

    @PostMapping("/manual")
    @Operation(summary = "Record a manually selected emotion (no image required)")
    public ResponseEntity<EmotionResponse> recordManualEmotion(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody Map<String, String> body) {
        Emotion emotion = Emotion.valueOf(body.get("emotion").toUpperCase());
        return ResponseEntity.ok(emotionService.recordManualEmotion(principal.getId(), emotion));
    }

    @GetMapping("/history")
    @Operation(summary = "Get emotion recognition history")
    public ResponseEntity<Page<EmotionResponse>> getHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(emotionService.getHistory(principal.getId(), pageable));
    }
}
