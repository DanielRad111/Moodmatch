package com.moodmatch.service.external;

import com.moodmatch.dto.ArtistSearchResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Spotify data pipe: token management, artist search, and album-art thumbnail fetch.
 * Recommendation fetching has been moved to {@link TrackLibraryService}.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SpotifyService {

    @Value("${app.spotify.client-id}")
    private String clientId;

    @Value("${app.spotify.client-secret}")
    private String clientSecret;

    private final WebClient webClient = WebClient.builder().build();

    private String cachedAccessToken;
    private LocalDateTime tokenExpiry;

    private synchronized String getAccessToken() {
        if (cachedAccessToken != null && tokenExpiry != null && LocalDateTime.now().isBefore(tokenExpiry)) {
            return cachedAccessToken;
        }
        log.info("Requesting new Spotify Access Token...");
        String credentials = Base64.getEncoder().encodeToString((clientId + ":" + clientSecret).getBytes());
        try {
            @SuppressWarnings("rawtypes")
            Map response = webClient.post()
                    .uri("https://accounts.spotify.com/api/token")
                    .header(HttpHeaders.AUTHORIZATION, "Basic " + credentials)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(BodyInserters.fromFormData("grant_type", "client_credentials"))
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

            if (response != null && response.containsKey("access_token")) {
                cachedAccessToken = (String) response.get("access_token");
                Integer expiresIn = (Integer) response.get("expires_in");
                tokenExpiry = LocalDateTime.now().plusSeconds(expiresIn - 60);
                log.info("Successfully retrieved Spotify Access Token.");
                return cachedAccessToken;
            }
        } catch (Exception e) {
            log.error("Failed to retrieve Spotify access token: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to retrieve Spotify access token", e);
        }
        throw new RuntimeException("Spotify token response did not contain access_token");
    }

    /** Album-art thumbnails for up to 50 track ids via the Spotify catalog API. */
    /**
     * Album-art thumbnails via the Spotify catalog. Uses the SINGLE-track endpoint
     * GET /v1/tracks/{id} per id — the batch /v1/tracks?ids= variant is 403 for
     * client-credentials apps. Results are cached on the Track row, so this only
     * runs for the handful of newly-shown tracks per request.
     */
    public Map<String, String> fetchThumbnails(List<String> trackIds) {
        Map<String, String> out = new HashMap<>();
        if (trackIds == null || trackIds.isEmpty()) return out;
        String token;
        try {
            token = getAccessToken();
        } catch (Exception e) {
            log.error("Spotify token error for thumbnails: {}", e.getMessage());
            return out;
        }
        for (String id : trackIds.stream().limit(10).toList()) {
            if (id == null || id.isBlank()) continue;
            try {
                Map response = webClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .scheme("https").host("api.spotify.com").path("/v1/tracks/{id}").build(id))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .retrieve().bodyToMono(Map.class).block();
                String url = extractAlbumImageUrl(response);
                if (url != null) out.put(id, url);
            } catch (Exception e) {
                log.warn("Spotify thumbnail fetch failed for {}: {}", id, e.getMessage());
            }
        }
        return out;
    }

    /** Pull album.images[0].url out of a Spotify track object. */
    private String extractAlbumImageUrl(Map<?, ?> track) {
        if (track == null || !(track.get("album") instanceof Map<?, ?> album)) return null;
        if (!(album.get("images") instanceof List<?> images) || images.isEmpty()) return null;
        if (images.get(0) instanceof Map<?, ?> img && img.get("url") instanceof String url) return url;
        return null;
    }

    // ── Artist Search (for profile page) ──────────────────────────────────────
    @SuppressWarnings("unchecked")
    public List<ArtistSearchResponse> searchArtists(String query) {
        String token = getAccessToken();
        try {
            Map response = webClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .scheme("https").host("api.spotify.com").path("/v1/search")
                            .queryParam("q", query)
                            .queryParam("type", "artist")
                            .queryParam("limit", 5)
                            .build())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

            List<ArtistSearchResponse> results = new ArrayList<>();
            if (response != null && response.containsKey("artists")) {
                List<Map<String, Object>> items = (List<Map<String, Object>>)
                        ((Map<String, Object>) response.get("artists")).get("items");
                if (items != null) {
                    for (Map<String, Object> artist : items) {
                        String imageUrl = null;
                        List<Map<String, Object>> images = (List<Map<String, Object>>) artist.get("images");
                        if (images != null && !images.isEmpty()) {
                            imageUrl = (String) images.get(0).get("url");
                        }
                        results.add(ArtistSearchResponse.builder()
                                .id((String) artist.get("id"))
                                .name((String) artist.get("name"))
                                .imageUrl(imageUrl)
                                .build());
                    }
                }
            }
            return results;
        } catch (Exception e) {
            log.error("Spotify artist search error: {}", e.getMessage());
            return List.of();
        }
    }
}
