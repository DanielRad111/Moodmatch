package com.moodmatch.service.external;

import com.moodmatch.dto.ArtistSearchResponse;
import com.moodmatch.entity.MusicRecommendation;
import com.moodmatch.enums.Emotion;
import com.moodmatch.entity.UserPreference;
import com.moodmatch.repository.RecommendationRepository;
import com.moodmatch.service.EmotionContentMatrix;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.LocalDateTime;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;

/**
 * Spotify data pipe + internal emotion scoring.
 *
 * Step 1: Broad fetch — search for tracks across diverse genres (NOT emotion keywords).
 *         Also fetch tracks from each preferred artist.
 * Step 2: Artist genre enrichment — batch-fetch artist metadata to get genre tags.
 * Step 3: Internal scoring — score each track via EmotionContentMatrix.
 * Step 4: Preference boost — bonus for preferred artists.
 * Step 5: Sort & return top N.
 *
 * Spotify is never asked for "sad music" — it just provides track/artist metadata.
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
    private final RecommendationRepository recommendationRepository;

    private String cachedAccessToken;
    private LocalDateTime tokenExpiry;

    // Broad genre queries to cycle through — NOT emotion-specific
    // Fetches a wide variety of tracks and scores them internally. Spotify limit=10 max per request.
    private static final List<String> BROAD_GENRE_QUERIES = List.of(
            "genre:pop", "genre:rock", "genre:jazz",
            "genre:classical", "genre:metal", "genre:folk",
            "genre:electronic", "genre:soul", "genre:hip-hop"
    );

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

    /**
     * Main entry point.
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, String>> getRecommendations(
            Emotion emotion, double confidence, UserPreference prefs,
            int limit, List<String> recentExternalIds) {

        String token = getAccessToken();
        Set<String> preferredArtists = resolvePreferredArtists(prefs);
        Set<String> preferredGenres = resolvePreferredGenres(prefs);

        log.info("Spotify broad fetch for emotion={} confidence={}", emotion, confidence);

        // ── Step 1: Broad track fetch ──────────────────────────────────────────
        // Fetch from broad genre queries + preferred artists
        List<Map<String, Object>> rawTracks = new ArrayList<>();
        Set<String> seenTrackIds = new HashSet<>();

        // ── Step 1a: Broad genre queries — tag each track with its source genre ──
        // Since /v1/artists is restricted, genre is inferred from the search query used.
        // Track objects get a synthetic "_sourceGenres" list for scoring.
        // Rate-limit protection: pick only 3 random genres per cycle (not all 9).
        List<String> shuffledQueries = new ArrayList<>(BROAD_GENRE_QUERIES);
        Collections.shuffle(shuffledQueries);
        List<String> selectedQueries = shuffledQueries.subList(0, Math.min(3, shuffledQueries.size()));

        for (String query : selectedQueries) {
            String genreTag = extractGenreFromQuery(query); // e.g. "genre:pop" → "pop"
            List<Map<String, Object>> fetched = searchTracks(query, token, 900);
            for (Map<String, Object> t : fetched) {
                String id = (String) t.get("id");
                if (id != null && seenTrackIds.add(id)) {
                    t.put("_sourceGenres", List.of(genreTag));
                    rawTracks.add(t);
                }
            }
        }

        // ── Step 1b: Preferred artist queries (max 2 per cycle) ────────────────
        List<String> artistList = new ArrayList<>(preferredArtists);
        Collections.shuffle(artistList);
        List<String> selectedArtists = artistList.subList(0, Math.min(2, artistList.size()));
        for (String artist : selectedArtists) {
            String artistQuery = "artist:\"" + artist + "\"";
            log.info("Spotify preferred artist query: '{}'", artistQuery);
            List<Map<String, Object>> fetched = searchTracks(artistQuery, token, 50);
            for (Map<String, Object> t : fetched) {
                String id = (String) t.get("id");
                if (id != null && seenTrackIds.add(id)) {
                    // Tag with _preferred_artist_ marker PLUS the user's preferred genres
                    // so scoreSpotify has real genre data for the emotion matrix
                    List<String> genreTags = new ArrayList<>();
                    genreTags.add("_preferred_artist_");
                    genreTags.addAll(preferredGenres); // e.g. ["rap", "trap"]
                    t.put("_sourceGenres", genreTags);
                    t.put("_preferredArtist", artist);
                    rawTracks.add(t);
                }
            }
        }

        // ── Step 1c: Preferred genre queries (max 2 per cycle) ─────────────────
        List<String> genreList = new ArrayList<>(preferredGenres);
        Collections.shuffle(genreList);
        List<String> selectedGenres = genreList.subList(0, Math.min(2, genreList.size()));
        for (String genre : selectedGenres) {
            String genreQuery = "genre:\"" + genre + "\"";
            log.info("Spotify preferred genre query: '{}'", genreQuery);
            List<Map<String, Object>> fetched = searchTracks(genreQuery, token, 50);
            for (Map<String, Object> t : fetched) {
                String id = (String) t.get("id");
                if (id != null && seenTrackIds.add(id)) {
                    t.put("_sourceGenres", List.of("_preferred_genre_", genre));
                    rawTracks.add(t);
                }
            }
        }

        // Anti-fatigue filter
        if (recentExternalIds != null) {
            rawTracks.removeIf(t -> recentExternalIds.contains(t.get("id")));
        }

        log.info("Spotify raw pool after anti-fatigue: {}", rawTracks.size());

        // ── Step 2+3: Score each track using source-genre tags ─────────────────
        List<Map<String, String>> scored = new ArrayList<>();
        for (Map<String, Object> track : rawTracks) {
            String trackId = (String) track.get("id");
            String title = (String) track.get("name");

            List<Map<String, Object>> artists = (List<Map<String, Object>>) track.get("artists");
            // Concatenate ALL artist names (for collabs/features like "Travis Scott, Bad Bunny")
            String artistName = (artists != null && !artists.isEmpty())
                    ? artists.stream()
                            .map(a -> (String) a.get("name"))
                            .filter(n -> n != null)
                            .reduce((a, b) -> a + ", " + b)
                            .orElse("Unknown Artist")
                    : "Unknown Artist";

            @SuppressWarnings("unchecked")
            List<String> sourceGenres = (List<String>) track.getOrDefault("_sourceGenres", List.of());

            // ── Artist Metadata Guardrail ──────────────────────────────────
            // Only applies to tracks fetched via the artist:"..." query route.
            // Spotify's search index sometimes returns tracks where the artist
            // is only mentioned in lyrics/credits. Validate that the track's
            // official artist name actually contains the queried VIP name.
            // Broad genre and preferred genre tracks are NOT affected.
            if (sourceGenres.contains("_preferred_artist_")) {
                String queriedArtist = (String) track.get("_preferredArtist");
                if (queriedArtist != null
                        && !artistName.toLowerCase().contains(queriedArtist.toLowerCase())) {
                    log.info("Guardrail: dropping '{}' by '{}' — does not match queried artist '{}'",
                            title, artistName, queriedArtist);
                    continue; // lyrics-index noise — skip
                }
            }

            // Detect if this track comes from a preferred artist or genre query
            // Uses substring matching to catch collabs/features (e.g. "Travis Scott" in "Travis Scott, Bad Bunny")
            boolean isPreferred = sourceGenres.contains("_preferred_artist_")
                    || sourceGenres.contains("_preferred_genre_")
                    || preferredArtists.stream().anyMatch(a ->
                            artistName.toLowerCase().contains(a.toLowerCase()));

            // Emotion score from matrix using the source genre tag
            java.util.Map<String, Double> personal = (prefs != null) ? prefs.getPersonalAdjustments() : null;
            double emotionScore = EmotionContentMatrix.scoreSpotify(emotion, confidence, sourceGenres, personal);

            // ── Emotional Veto / VIP Pass ────────────────────────────────────
            // If the track belongs to a preferred artist, grant a "VIP Pass":
            //   - Bypass the veto entirely (no emotion threshold check)
            //   - Apply the 0.40 safety floor
            //   - Tag as COMFORT → gets the VIP bonus in hybrid scoring
            //
            // For generic tracks, the veto fires if the raw score indicates
            // explicit genre antagonism (0.0 < score < 0.15) AND it's not
            // a fallback/unmapped score.
            boolean emotionallyCompatible;
            if (isPreferred) {
                // VIP Pass — preferred artists are never vetoed
                emotionallyCompatible = true;
            } else {
                double fallbackScore = confidence * 0.3;
                boolean isFallbackScore = Math.abs(emotionScore - fallbackScore) < 0.001;
                boolean isUnmapped = Math.abs(emotionScore - 0.0) < 0.001;
                emotionallyCompatible = isFallbackScore || isUnmapped || emotionScore >= 0.15;
            }

            if (isPreferred && emotionallyCompatible && emotionScore < 0.40) {
                // Moderate safety floor — only for emotionally compatible preferred tracks
                emotionScore = 0.40;
            }

            double finalScore = emotionScore;

            // Thumbnail
            String thumbnail = "https://via.placeholder.com/300?text=No+Cover";
            Map<String, Object> album = (Map<String, Object>) track.get("album");
            if (album != null) {
                List<Map<String, Object>> images = (List<Map<String, Object>>) album.get("images");

                if (images != null && !images.isEmpty()) {
                    thumbnail = (String) images.get(0).get("url");
                }
            }

            Map<String, String> rec = new HashMap<>();
            rec.put("id", trackId);
            rec.put("title", title);
            rec.put("artist", artistName);
            rec.put("thumbnail", thumbnail);
            rec.put("score", String.valueOf(finalScore));
            rec.put("source", (isPreferred && emotionallyCompatible) ? "COMFORT" : "MOOD");
            // Store primary genre for adaptive feedback loop
            String primaryGenre = sourceGenres.stream()
                    .filter(g -> !g.startsWith("_"))
                    .findFirst().orElse("unknown");
            rec.put("genre", primaryGenre);
            scored.add(rec);

            log.debug("Spotify scored '{}' by '{}' genres={} emotionScore={} final={}",
                    title, artistName, sourceGenres, emotionScore, finalScore);
        }

        // ── Step 5: Sort & return top N ───────────────────────────────────────
        scored.sort(Comparator.comparingDouble(m -> -Double.parseDouble(m.get("score"))));

        // Emergency fill: if scored list is still short, add unsorted items
        if (scored.size() < limit && !rawTracks.isEmpty()) {
            log.warn("Spotify scored pool has only {} items for limit={}", scored.size(), limit);
        }

        log.info("Spotify returning top {} from {} scored candidates", limit, scored.size());
        return scored.stream().limit(limit).collect(Collectors.toList());
    }

    /**
     * Search Spotify for up to 10 tracks matching the given query.
     * Uses a single API call with a random offset for diversity.
     * Includes throttling (500ms) and a 429 fallback with curated tracks.
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> searchTracks(String query, String token, int maxOffset) {
        try {
            // Throttle: space out requests to avoid 429 rate-limiting
            Thread.sleep(500);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }

        try {
            // Random offset for diversity — Spotify caps at 1000, staying within safe bounds
            final int offset = maxOffset > 0 ? new Random().nextInt(maxOffset) : 0;

            Map response = webClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .scheme("https").host("api.spotify.com").path("/v1/search")
                            .queryParam("q", query)
                            .queryParam("type", "track")
                            .queryParam("limit", 10)
                            .queryParam("offset", offset)
                            .queryParam("market", "US")
                            .build())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

            if (response != null && response.containsKey("tracks")) {
                Map<String, Object> tracks = (Map<String, Object>) response.get("tracks");
                List<Map<String, Object>> items = (List<Map<String, Object>>) tracks.get("items");
                return items != null ? items : List.of();
            }
        } catch (Exception e) {
            String msg = e.getMessage() != null ? e.getMessage() : "";
            if (msg.contains("429")) {
                log.warn("Spotify 429 rate-limited for query '{}' — returning fallback tracks", query);
                return buildFallbackTracks();
            }
            log.error("Spotify search error for query '{}': {}", query, msg);
        }
        return List.of();
    }

    /**
     * Database-backed fallback: query the last 50 global music recommendations
     * across ALL users, deduplicate by externalId, and map them back into the
     * raw track format the scoring pipeline expects.
     * Falls back to a minimal hardcoded list if the DB is also empty (cold start).
     */
    private List<Map<String, Object>> buildFallbackTracks() {
        try {
            List<MusicRecommendation> dbTracks = recommendationRepository
                    .findRecentGlobalMusicRecommendations(PageRequest.of(0, 50));

            if (dbTracks != null && !dbTracks.isEmpty()) {
                // Deduplicate by externalId, preserving order (most recent first)
                Set<String> seenIds = new LinkedHashSet<>();
                List<Map<String, Object>> fallback = new ArrayList<>();

                for (MusicRecommendation rec : dbTracks) {
                    if (rec.getExternalId() != null && seenIds.add(rec.getExternalId())) {
                        Map<String, Object> track = new HashMap<>();
                        track.put("id", rec.getExternalId());
                        track.put("name", rec.getTitle() != null ? rec.getTitle() : "Unknown");
                        track.put("artists", List.of(Map.of("name",
                                rec.getArtist() != null ? rec.getArtist() : "Unknown Artist")));
                        // Use the real thumbnail from the DB if available
                        String thumbnail = rec.getThumbnailUrl() != null
                                ? rec.getThumbnailUrl()
                                : "https://via.placeholder.com/300?text=No+Cover";
                        track.put("album", Map.of("images", List.of(Map.of("url", thumbnail))));
                        // Tag as generic pop so the matrix can still score it
                        track.put("_sourceGenres", List.of("pop"));
                        fallback.add(track);
                    }
                }

                if (!fallback.isEmpty()) {
                    log.info("429 fallback: loaded {} unique tracks from DB history", fallback.size());
                    Collections.shuffle(fallback);
                    return fallback;
                }
            }
        } catch (Exception e) {
            log.warn("429 fallback: DB query failed, using hardcoded fallback: {}", e.getMessage());
        }

        // Cold start: DB has no music recommendations yet
        log.info("429 fallback: DB empty (cold start), using hardcoded tracks");
        List<Map<String, Object>> hardcoded = new ArrayList<>();
        hardcoded.add(coldStartTrack("4cOdK2wGLETKBW3PvgPWqT", "Never Gonna Give You Up", "Rick Astley", "pop"));
        hardcoded.add(coldStartTrack("3n3Ppam7vgaVa1iaRUc9Lp", "Mr. Brightside", "The Killers", "rock"));
        hardcoded.add(coldStartTrack("0VjIjW4GlUZAMYd2vXMi3b", "Blinding Lights", "The Weeknd", "r&b"));
        hardcoded.add(coldStartTrack("5HCyWlXZPP0y6Gqq8TgA20", "HUMBLE.", "Kendrick Lamar", "hip hop"));
        hardcoded.add(coldStartTrack("7qiZfU4dY1lWllzX7mPBI3", "Shape of You", "Ed Sheeran", "pop"));
        return hardcoded;
    }

    private Map<String, Object> coldStartTrack(String id, String name, String artist, String genre) {
        Map<String, Object> track = new HashMap<>();
        track.put("id", id);
        track.put("name", name);
        track.put("artists", List.of(Map.of("name", artist)));
        track.put("_sourceGenres", List.of(genre));
        track.put("album", Map.of("images", List.of(Map.of("url",
                "https://via.placeholder.com/300?text=" + artist.replace(" ", "+")))));
        return track;
    }


    /**
     * Extracts the genre tag from a genre: search query.
     * e.g. "genre:pop" -> "pop", "genre:hip-hop" -> "hip hop"
     */
    private String extractGenreFromQuery(String query) {
        if (query.startsWith("genre:")) {
            return query.substring(6).replace("-", " ").trim();
        }
        return query.trim();
    }

    private Set<String> resolvePreferredArtists(UserPreference prefs) {
        if (prefs == null || prefs.getPreferredArtists() == null) return Set.of();
        return new HashSet<>(prefs.getPreferredArtists());
    }

    private Set<String> resolvePreferredGenres(UserPreference prefs) {
        if (prefs == null || prefs.getPreferredMusicGenres() == null) return Set.of();
        return new HashSet<>(prefs.getPreferredMusicGenres());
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
