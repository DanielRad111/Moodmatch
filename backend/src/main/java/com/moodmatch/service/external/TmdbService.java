package com.moodmatch.service.external;

import com.moodmatch.enums.Emotion;
import com.moodmatch.entity.UserPreference;
import com.moodmatch.service.EmotionContentMatrix;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.*;
import java.util.stream.Collectors;

/**
 * TMDB data pipe + internal emotion scoring.
 *
 * Fetches a broad pool of movies from TMDB Discover API (no emotion filtering),
 * then scores each movie internally using EmotionContentMatrix based on its
 * genre IDs and the CNN-detected emotion + confidence.
 *
 * TMDB is never asked "what are sad movies?" — it just provides raw data.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TmdbService {

    @Value("${app.tmdb.api-key}")
    private String apiKey;

    private final WebClient webClient = WebClient.builder().build();

    // Map frontend genre strings to TMDB genre IDs (used for user preference scoring bonus)
    private static final Map<String, Integer> GENRE_STRING_TO_ID = Map.ofEntries(
            Map.entry("Action", 28), Map.entry("Adventure", 12), Map.entry("Animation", 16),
            Map.entry("Comedy", 35), Map.entry("Crime", 80), Map.entry("Documentary", 99),
            Map.entry("Drama", 18), Map.entry("Family", 10751), Map.entry("Fantasy", 14),
            Map.entry("History", 36), Map.entry("Horror", 27), Map.entry("Music", 10402),
            Map.entry("Mystery", 9648), Map.entry("Romance", 10749), Map.entry("Science Fiction", 878),
            Map.entry("Thriller", 53), Map.entry("War", 10752), Map.entry("Western", 37)
    );

    // Broad genre pools to cycle through for diverse candidate fetching
    // These are NOT emotion-filtered — fetches a wide variety of movies and scores them internally
    private static final List<String> BROAD_GENRE_POOLS = List.of(
            "28|12|16|35|80", // Action, Adventure, Animation, Comedy, Crime
            "99|18|10751|14|36", // Documentary, Drama, Family, Fantasy, History
            "27|10402|9648|10749|878", // Horror, Music, Mystery, Romance, Sci-Fi
            "53|10752|37" // Thriller, War, Western
    );

    /**
     * Main entry point.
     * Fetches a broad pool of movies, scores each with the EmotionContentMatrix,
     * applies preference/anti-fatigue adjustments, and returns top `limit` results.
     *
     * @param emotion          CNN-detected emotion
     * @param confidence       CNN confidence (0.0–1.0)
     * @param prefs            user preferences
     * @param limit            number of recommendations to return
     * @param recentExternalIds IDs to skip (anti-fatigue)
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, String>> getRecommendations(
            Emotion emotion, double confidence, UserPreference prefs,
            int limit, List<String> recentExternalIds) {

        log.info("TMDB broad fetch for emotion={} confidence={}", emotion, confidence);

        // Resolve preferred genre IDs for preference bonus
        Set<Integer> preferredGenreIds = resolvePreferredGenreIds(prefs);

        // Fetch a large diverse pool (4 page samples × 20 = up to 80 candidates)
        List<Map<String, Object>> rawCandidates = fetchBroadPool(recentExternalIds, preferredGenreIds);

        // Emergency: if the anti-fatigue filter wiped the entire pool, retry without it
        if (rawCandidates.isEmpty()) {
            log.warn("TMDB pool was empty after anti-fatigue filter, retrying without filter.");
            rawCandidates = fetchBroadPool(null, preferredGenreIds);
        }

        log.info("TMDB raw pool size: {}", rawCandidates.size());

        // Score each candidate internally
        List<Map<String, String>> scored = new ArrayList<>();
        for (Map<String, Object> movie : rawCandidates) {
            List<Integer> genreIds = (List<Integer>) movie.getOrDefault("genre_ids", List.of());
            java.util.Map<String, Double> personal = (prefs != null) ? prefs.getPersonalAdjustments() : null;
            double emotionScore = EmotionContentMatrix.scoreTmdb(emotion, confidence, genreIds, personal);

            // Preference bonus: +0.15 if any genre overlaps with user's preferred genres
            double prefBonus = 0.0;
            if (!preferredGenreIds.isEmpty() && genreIds.stream().anyMatch(preferredGenreIds::contains)) {
                prefBonus = 0.15;
            }

            double finalScore = Math.min(emotionScore + prefBonus, 1.0);

            String movieId = String.valueOf(movie.get("id"));
            String title = (String) movie.getOrDefault("title", "Unknown");
            String posterPath = (String) movie.get("poster_path");
            String thumbnail = (posterPath != null && !posterPath.isEmpty())
                    ? "https://image.tmdb.org/t/p/w500" + posterPath
                    : "https://via.placeholder.com/300?text=No+Cover";

            Map<String, String> rec = new HashMap<>();
            rec.put("id", movieId);
            rec.put("title", title);
            rec.put("director", "Various");
            rec.put("thumbnail", thumbnail);
            rec.put("score", String.valueOf(finalScore));
            rec.put("source", prefBonus > 0 ? "COMFORT" : "MOOD");
            scored.add(rec);

            log.debug("TMDB scored '{}' genres={} emotionScore={} prefBonus={} final={}", title, genreIds, emotionScore, prefBonus, finalScore);
        }

        // Sort by score descending, take top `limit`
        scored.sort(Comparator.comparingDouble(m -> -Double.parseDouble(m.get("score"))));

        log.info("TMDB returning top {} from {} scored candidates", limit, scored.size());
        return scored.stream().limit(limit).collect(Collectors.toList());
    }

    /**
     * Fetch a broad, emotion-agnostic pool of movies.
     * Samples one random page from each broad genre group, plus one for preferred genres.
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> fetchBroadPool(List<String> recentIds, Set<Integer> preferredGenreIds) {
        List<Map<String, Object>> pool = new ArrayList<>();

        List<String> groupsToFetch = new ArrayList<>(BROAD_GENRE_POOLS);
        if (preferredGenreIds != null && !preferredGenreIds.isEmpty()) {
            String prefGroup = preferredGenreIds.stream().map(String::valueOf).collect(Collectors.joining("|"));
            groupsToFetch.add(prefGroup);
            log.info("Adding preferred genre group to TMDB fetch: {}", prefGroup);
        }

        for (String genreGroup : groupsToFetch) {
            try {
                // Pick a random page within the first 20 pages (safety cap) for diversity
                int randomPage = new Random().nextInt(20) + 1;
                final int page = randomPage;
                Map pageResponse = webClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .scheme("https").host("api.themoviedb.org")
                                .path("/3/discover/movie")
                                .queryParam("with_genres", genreGroup)
                                .queryParam("sort_by", "popularity.desc")
                                .queryParam("vote_count.gte", 200)
                                .queryParam("page", page)
                                .build())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                        .header(HttpHeaders.ACCEPT, "application/json")
                        .retrieve()
                        .bodyToMono(Map.class)
                        .block();

                if (pageResponse != null && pageResponse.containsKey("results")) {
                    List<Map<String, Object>> movies = (List<Map<String, Object>>) pageResponse.get("results");
                    for (Map<String, Object> movie : movies) {
                        String id = String.valueOf(movie.get("id"));
                        if (recentIds != null && recentIds.contains(id)) {
                            log.debug("Anti-Fatigue: skipping TMDB movie {}", id);
                            continue;
                        }
                        pool.add(movie);
                    }
                }
                log.info("TMDB genre group '{}': page={}, fetched {} movies", genreGroup, page, pool.size());

            } catch (Exception e) {
                log.error("TMDB broad fetch error for genre group '{}': {}", genreGroup, e.getMessage());
            }
        }

        // Shuffle so candidates from different genre groups are mixed
        Collections.shuffle(pool);
        return pool;
    }

    private Set<Integer> resolvePreferredGenreIds(UserPreference prefs) {
        if (prefs == null || prefs.getPreferredMovieGenres() == null) return Set.of();
        Set<Integer> ids = new HashSet<>();
        for (String genre : prefs.getPreferredMovieGenres()) {
            Integer id = GENRE_STRING_TO_ID.get(genre.trim());
            if (id != null) ids.add(id);
        }
        return ids;
    }
}
