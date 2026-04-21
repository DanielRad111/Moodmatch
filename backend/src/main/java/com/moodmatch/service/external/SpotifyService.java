package com.moodmatch.service.external;

import com.moodmatch.enums.Emotion;
import com.moodmatch.entity.UserPreference;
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

    // Map each emotion to up to 5 valid Spotify seed genres
    private static final Map<Emotion, String> EMOTION_SEED_GENRES = Map.of(
            Emotion.HAPPY, "pop,dance,happy",
            Emotion.SAD, "acoustic,piano,sad",
            Emotion.ANGRY, "metal,punk,hard-rock",
            Emotion.FEAR, "ambient,industrial",
            Emotion.SURPRISE, "electronic,edm",
            Emotion.DISGUST, "grunge,heavy-metal",
            Emotion.NEUTRAL, "chill,jazz,study"
    );

    private synchronized String getAccessToken() {
        if (cachedAccessToken != null && tokenExpiry != null && LocalDateTime.now().isBefore(tokenExpiry)) {
            return cachedAccessToken;
        }

        log.info("Requesting new Spotify Access Token...");
        
        String credentials = Base64.getEncoder().encodeToString((clientId + ":" + clientSecret).getBytes());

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
            tokenExpiry = LocalDateTime.now().plusSeconds(expiresIn - 60); // 1 minute buffer
            log.info("Successfully retrieved Spotify Access Token.");
            return cachedAccessToken;
        }

        throw new RuntimeException("Failed to retrieve Spotify access token");
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, String>> getRecommendations(Emotion emotion, UserPreference prefs, int limit) {
        String token = getAccessToken();

        String seedGenres = EMOTION_SEED_GENRES.getOrDefault(emotion, "pop");
        String[] genreArray = seedGenres.split(",");
        String queryGenre = genreArray[new java.util.Random().nextInt(genreArray.length)];

        String emotionQuery = "genre:\"" + queryGenre + "\"";
        List<Map<String, String>> blendedResults = new ArrayList<>(fetchFromSpotify(emotionQuery, token, limit));

        // Query user preferences if defined
        if (prefs != null) {
            String personalQuery = "";
            List<String> userGenres = prefs.getPreferredMusicGenres();
            if (userGenres != null && !userGenres.isEmpty()) {
                personalQuery += userGenres.get(new java.util.Random().nextInt(userGenres.size()));
            }

            List<String> userArtists = prefs.getPreferredArtists();
            if (userArtists != null && !userArtists.isEmpty()) {
                personalQuery += " " + userArtists.get(new java.util.Random().nextInt(userArtists.size()));
            }

            if (!personalQuery.trim().isEmpty()) {
                List<Map<String, String>> personalResults = fetchFromSpotify(personalQuery.trim(), token, limit);
                // Merge results and deduplicate
                for (Map<String, String> rec : personalResults) {
                    if (blendedResults.stream().noneMatch(existing -> existing.get("id").equals(rec.get("id")))) {
                        blendedResults.add(rec);
                    }
                }
            }
        }

        // Shuffle results to blend explicit preferences and base emotion
        java.util.Collections.shuffle(blendedResults);
        
        // Enforce result limit
        return blendedResults.stream().limit(limit).collect(java.util.stream.Collectors.toList());
    }

    private List<Map<String, String>> fetchFromSpotify(String queryValue, String token, int limit) {
        final int randomOffset = new java.util.Random().nextInt(50);
        log.info("Executing isolated Spotify search. query: '{}', offset: {}", queryValue, randomOffset);

        try {
            @SuppressWarnings("rawtypes")
            Map response = webClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .scheme("https")
                            .host("api.spotify.com")
                            .path("/v1/search")
                            .queryParam("q", queryValue)
                            .queryParam("type", "track")
                            .queryParam("limit", limit)
                            .queryParam("offset", randomOffset)
                            .build())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

            List<Map<String, String>> results = new ArrayList<>();
            if (response != null && response.containsKey("tracks")) {
                Map<String, Object> tracksWrapper = (Map<String, Object>) response.get("tracks");
                List<Map<String, Object>> items = (List<Map<String, Object>>) tracksWrapper.get("items");

                if (items != null) {
                    for (Map<String, Object> track : items) {
                        Map<String, String> rec = new HashMap<>();
                        rec.put("id", (String) track.get("id"));
                        rec.put("title", (String) track.get("name"));

                        List<Map<String, Object>> artists = (List<Map<String, Object>>) track.get("artists");
                        rec.put("artist", (artists != null && !artists.isEmpty()) ? (String) artists.get(0).get("name") : "Unknown Artist");

                        Map<String, Object> album = (Map<String, Object>) track.get("album");
                        if (album != null) {
                            List<Map<String, Object>> images = (List<Map<String, Object>>) album.get("images");
                            if (images != null && !images.isEmpty()) {
                                rec.put("thumbnail", (String) images.get(0).get("url"));
                            }
                        }
                        if (!rec.containsKey("thumbnail")) {
                            rec.put("thumbnail", "https://via.placeholder.com/300?text=No+Cover");
                        }
                        results.add(rec);
                    }
                }
            }
            return results;
        } catch (Exception e) {
            log.error("Spotify API Isolated Search Error: {}", e.getMessage());
            return new ArrayList<>(); // Return empty cleanly on isolated errors to preserve the blend
        }
    }
}
