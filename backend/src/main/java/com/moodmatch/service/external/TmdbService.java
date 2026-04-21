package com.moodmatch.service.external;

import com.moodmatch.enums.Emotion;
import com.moodmatch.entity.UserPreference;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class TmdbService {

    @Value("${app.tmdb.api-key}")
    private String apiKey;

    private final WebClient webClient = WebClient.builder().build();

    // Map each Emotion to TMDB integer category IDs for /discover parsing
    private static final Map<Emotion, List<Integer>> EMOTION_GENRE_IDS = Map.of(
            Emotion.HAPPY, List.of(35, 10402), // Comedy, Music
            Emotion.SAD, List.of(18, 10749),   // Drama, Romance
            Emotion.ANGRY, List.of(28, 53),    // Action, Thriller
            Emotion.FEAR, List.of(27, 9648),   // Horror, Mystery
            Emotion.SURPRISE, List.of(878, 14),// Sci-Fi, Fantasy
            Emotion.DISGUST, List.of(27, 53),  // Horror, Thriller
            Emotion.NEUTRAL, List.of(99, 36)   // Documentary, History
    );

    // Map common string genres explicitly from frontend user dropdowns to exact TMDB integers
    private static final Map<String, Integer> MOVIE_GENRE_STRINGS_TO_IDS = Map.ofEntries(
            Map.entry("Action", 28), Map.entry("Adventure", 12), Map.entry("Animation", 16),
            Map.entry("Comedy", 35), Map.entry("Crime", 80), Map.entry("Documentary", 99),
            Map.entry("Drama", 18), Map.entry("Family", 10751), Map.entry("Fantasy", 14),
            Map.entry("History", 36), Map.entry("Horror", 27), Map.entry("Music", 10402),
            Map.entry("Mystery", 9648), Map.entry("Romance", 10749), Map.entry("Science Fiction", 878),
            Map.entry("Thriller", 53), Map.entry("War", 10752), Map.entry("Western", 37)
    );

    @SuppressWarnings("unchecked")
    public List<Map<String, String>> getRecommendations(Emotion emotion, UserPreference prefs, int limit) {
        
        List<Integer> emotionIds = EMOTION_GENRE_IDS.getOrDefault(emotion, List.of(18));
        Integer baseEmotionId = emotionIds.get(new java.util.Random().nextInt(emotionIds.size()));
        
        Integer basePreferenceId = null;
        if (prefs != null && prefs.getPreferredMovieGenres() != null && !prefs.getPreferredMovieGenres().isEmpty()) {
            List<String> prefsList = prefs.getPreferredMovieGenres();
            String randomPref = prefsList.get(new java.util.Random().nextInt(prefsList.size()));
            for (Map.Entry<String, Integer> entry : MOVIE_GENRE_STRINGS_TO_IDS.entrySet()) {
                if (entry.getKey().equalsIgnoreCase(randomPref.trim())) {
                    basePreferenceId = entry.getValue();
                    break;
                }
            }
        }

        // Execute Crossover Blend (Boolean AND intersection)
        List<Map<String, String>> results = new ArrayList<>();
        if (basePreferenceId != null && !baseEmotionId.equals(basePreferenceId)) {
            String crossoverQuery = baseEmotionId + "," + basePreferenceId;
            log.info("Attempting TMDB Crossover Blend: {}", crossoverQuery);
            results = fetchFromTmdb(crossoverQuery, limit);
        }

        // Fallback to Parallel Blending if crossover intersection yields no results
        if (results.isEmpty()) {
            log.info("TMDB Crossover returned 0 movies. Falling back to Parallel Blending.");
            List<Map<String, String>> emotionMovies = fetchFromTmdb(String.valueOf(baseEmotionId), limit);
            results.addAll(emotionMovies);
            
            if (basePreferenceId != null) {
                List<Map<String, String>> personalMovies = fetchFromTmdb(String.valueOf(basePreferenceId), limit);
                for (Map<String, String> rec : personalMovies) {
                    if (results.stream().noneMatch(existing -> existing.get("id").equals(rec.get("id")))) {
                        results.add(rec);
                    }
                }
            }
            java.util.Collections.shuffle(results);
        }

        return results.stream().limit(limit).collect(Collectors.toList());
    }

    private List<Map<String, String>> fetchFromTmdb(String queryGenres, int limit) {
        try {
            @SuppressWarnings("rawtypes")
            Map response = webClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .scheme("https")
                            .host("api.themoviedb.org")
                            .path("/3/discover/movie")
                            .queryParam("with_genres", queryGenres)
                            .queryParam("sort_by", "popularity.desc")
                            .queryParam("page", new java.util.Random().nextInt(5) + 1)
                            .build())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .header(HttpHeaders.ACCEPT, "application/json")
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

            List<Map<String, String>> results = new ArrayList<>();

            if (response != null && response.containsKey("results")) {
                List<Map<String, Object>> movies = (List<Map<String, Object>>) response.get("results");
                
                // Return top X movies up to the "limit" bound
                int count = 0;
                for (Map<String, Object> movie : movies) {
                    if (count >= limit) break;
                    
                    Map<String, String> rec = new HashMap<>();
                    
                    // JSON parsing
                    rec.put("id", String.valueOf(movie.get("id")));
                    rec.put("title", (String) movie.get("title"));
                    
                    // Skip subsequent director queries to optimize response latency
                    rec.put("director", "Various");
                    
                    // Build absolute poster path
                    String posterPath = (String) movie.get("poster_path");
                    if (posterPath != null && !posterPath.isEmpty()) {
                        rec.put("thumbnail", "https://image.tmdb.org/t/p/w500" + posterPath);
                    } else {
                        rec.put("thumbnail", "https://via.placeholder.com/300?text=No+Cover");
                    }

                    results.add(rec);
                    count++;
                }
            }
            return results;

        } catch (Exception e) {
            String errorMsg = "Error communicating with TMDB API: " + e.getMessage();
            if (e instanceof org.springframework.web.reactive.function.client.WebClientResponseException ex) {
                errorMsg += " Body: " + ex.getResponseBodyAsString();
            }
            log.error(errorMsg, e);
            throw new RuntimeException(errorMsg);
        }
    }
}
