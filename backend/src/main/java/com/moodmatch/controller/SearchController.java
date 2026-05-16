package com.moodmatch.controller;

import com.moodmatch.dto.ArtistSearchResponse;
import com.moodmatch.service.external.SpotifyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/search")
@RequiredArgsConstructor
public class SearchController {

    private final SpotifyService spotifyService;

    @GetMapping("/artists")
    public ResponseEntity<List<ArtistSearchResponse>> searchArtists(@RequestParam String q) {
        if (q == null || q.trim().isEmpty()) {
            return ResponseEntity.badRequest().build();
        }
        List<ArtistSearchResponse> results = spotifyService.searchArtists(q);
        return ResponseEntity.ok(results);
    }
}
