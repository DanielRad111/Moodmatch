package com.moodmatch.service.external;

import com.moodmatch.entity.Track;
import com.moodmatch.entity.UserPreference;
import com.moodmatch.enums.Emotion;
import com.moodmatch.repository.TrackRepository;
import com.moodmatch.service.AudioMoodScorer;
import com.moodmatch.service.EmotionAudioTarget;
import com.moodmatch.service.EmotionContentMatrix;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Local-dataset music candidate source; replaces SpotifyService's mood fetch. */
@Service
@RequiredArgsConstructor
@Slf4j
public class TrackLibraryService {

    private static final double DELTA = 0.25;          // valence/energy box half-width
    private static final int POOL = 100;               // candidate pool size
    private static final double COMFORT_FLOOR = 0.5;   // min audio-fit for a preferred artist to qualify
    private static final int COMFORT_CAP = 3;          // max preferred-artist slots (reserve >=2 for discovery)

    private final TrackRepository trackRepository;

    public List<Map<String, String>> getRecommendations(Emotion emotion, double confidence,
            UserPreference prefs, int limit, List<String> recentIds) {
        EmotionAudioTarget.Target t = EmotionAudioTarget.forEmotion(emotion);
        List<Track> pool = trackRepository.sampleInBox(
                t.valence() - DELTA, t.valence() + DELTA, t.energy() - DELTA, t.energy() + DELTA, POOL);
        if (pool.size() < limit) {
            // widen the box once if the mood region is sparsely populated
            pool = trackRepository.sampleInBox(t.valence() - 2 * DELTA, t.valence() + 2 * DELTA,
                    t.energy() - 2 * DELTA, t.energy() + 2 * DELTA, POOL);
        }
        log.info("TrackLibrary: emotion={} target=({},{}) pool={}", emotion, t.valence(), t.energy(), pool.size());

        List<Map<String, String>> mood = scorePool(pool, emotion, confidence, prefs, recentIds, limit);
        List<Map<String, String>> comfort = comfortPicks(emotion, confidence, prefs, recentIds);
        if (comfort.isEmpty()) return mood;

        // Merge: preferred-artist COMFORT picks first (they get the VIP boost downstream),
        // then mood tracks (deduped), capped at limit so >=2 slots stay for discovery.
        Set<String> comfortIds = new HashSet<>();
        for (Map<String, String> c : comfort) comfortIds.add(c.get("id"));
        List<Map<String, String>> merged = new ArrayList<>(comfort);
        for (Map<String, String> m : mood) {
            if (merged.size() >= limit) break;
            if (!comfortIds.contains(m.get("id"))) merged.add(m);
        }
        log.info("TrackLibrary: injected {} preferred-artist COMFORT pick(s)", comfort.size());
        return merged;
    }

    /**
     * One best-fitting track per preferred artist, kept only if it is reasonably
     * on-mood (audio fit >= COMFORT_FLOOR), tagged COMFORT so RecommendationService's
     * VIP/preference boost applies. Shuffled and capped so discovery slots remain.
     */
    List<Map<String, String>> comfortPicks(Emotion emotion, double confidence,
            UserPreference prefs, List<String> recentIds) {
        if (prefs == null || prefs.getPreferredArtists() == null || prefs.getPreferredArtists().isEmpty()) {
            return new ArrayList<>();
        }
        EmotionAudioTarget.Target t = EmotionAudioTarget.forEmotion(emotion);
        Map<String, Double> personal = prefs.getPersonalAdjustments();
        Set<String> recent = new HashSet<>(recentIds != null ? recentIds : List.of());

        List<Map<String, String>> picks = new ArrayList<>();
        for (String artist : prefs.getPreferredArtists()) {
            if (artist == null || artist.isBlank()) continue;
            List<Track> nearest = trackRepository.findNearestByArtist(
                    "%" + artist.trim() + "%", t.valence(), t.energy(), 1);
            if (nearest.isEmpty()) continue;
            Track tr = nearest.get(0);
            if (tr.getTrackId() == null || recent.contains(tr.getTrackId())) continue;
            double audio = AudioMoodScorer.audioScore(tr.getValence(), tr.getEnergy(), t);
            if (audio < COMFORT_FLOOR) continue; // not reasonably on-mood for this emotion
            String genre = tr.getGenre() != null ? tr.getGenre() : "";
            double genreScore = EmotionContentMatrix.scoreSpotify(emotion, confidence, List.of(genre), personal);
            picks.add(buildRec(tr, AudioMoodScorer.combined(audio, genreScore), "COMFORT"));
        }
        Collections.shuffle(picks);
        return new ArrayList<>(picks.stream().limit(COMFORT_CAP).toList());
    }

    private Map<String, String> buildRec(Track tr, double score, String source) {
        Map<String, String> rec = new HashMap<>();
        rec.put("id", tr.getTrackId());
        rec.put("title", tr.getTrackName());
        rec.put("artist", tr.getArtistName());
        rec.put("genre", tr.getGenre());
        rec.put("score", String.valueOf(score));
        rec.put("source", source);
        rec.put("thumbnail", tr.getThumbnailUrl() != null ? tr.getThumbnailUrl() : "");
        return rec;
    }

    List<Map<String, String>> scorePool(List<Track> pool, Emotion emotion, double confidence,
            UserPreference prefs, List<String> recentIds, int limit) {
        EmotionAudioTarget.Target t = EmotionAudioTarget.forEmotion(emotion);
        Map<String, Double> personal = (prefs != null) ? prefs.getPersonalAdjustments() : null;
        Set<String> recent = new HashSet<>(recentIds != null ? recentIds : List.of());

        List<Map<String, String>> scored = new ArrayList<>();
        for (Track tr : pool) {
            if (tr.getTrackId() == null || recent.contains(tr.getTrackId())) continue;
            double audio = AudioMoodScorer.audioScore(tr.getValence(), tr.getEnergy(), t);
            String genre = tr.getGenre() != null ? tr.getGenre() : "";
            double genreScore = EmotionContentMatrix.scoreSpotify(emotion, confidence, List.of(genre), personal);
            double score = AudioMoodScorer.combined(audio, genreScore);
            scored.add(buildRec(tr, score, "MOOD"));
        }
        scored.sort(Comparator.comparingDouble(m -> -Double.parseDouble(m.get("score"))));
        // Return a mutable list: RecommendationService sorts this candidate pool in place.
        return new ArrayList<>(scored.stream().limit(limit).toList());
    }
}
