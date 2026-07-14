package com.moodmatch.service.external;

import com.moodmatch.entity.Track;
import com.moodmatch.entity.UserPreference;
import com.moodmatch.enums.Emotion;
import com.moodmatch.repository.TrackRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrackLibraryServiceTest {

    @Mock private TrackRepository trackRepository;
    @InjectMocks private TrackLibraryService service;

    private Track track(String id, String genre, double valence, double energy) {
        return Track.builder().trackId(id).trackName("T-" + id).artistName("A-" + id)
                .genre(genre).valence(valence).energy(energy).build();
    }

    private UserPreference prefsWithArtists(String... artists) {
        return UserPreference.builder().preferredArtists(List.of(artists)).build();
    }

    @Test
    void qualifyingPreferredArtistIsInjectedAsComfort() {
        // Travis' saddest track (v0.06, e0.43) fits SAD target (0.20,0.25): audio ~0.84 >= 0.5 floor.
        when(trackRepository.findNearestByArtist(eq("%Travis Scott%"), anyDouble(), anyDouble(), eq(1)))
                .thenReturn(List.of(track("ts1", "rap", 0.06, 0.43)));
        List<Map<String, String>> picks = service.comfortPicks(
                Emotion.SAD, 1.0, prefsWithArtists("Travis Scott"), List.of());
        assertThat(picks).hasSize(1);
        assertThat(picks.get(0)).containsEntry("id", "ts1").containsEntry("source", "COMFORT");
    }

    @Test
    void offMoodPreferredArtistIsExcluded() {
        // A hype track (v0.9, e0.9) is far from SAD -> audio ~0.32 < 0.5 floor.
        when(trackRepository.findNearestByArtist(eq("%HypeGuy%"), anyDouble(), anyDouble(), eq(1)))
                .thenReturn(List.of(track("hg1", "edm", 0.9, 0.9)));
        assertThat(service.comfortPicks(Emotion.SAD, 1.0, prefsWithArtists("HypeGuy"), List.of()))
                .isEmpty();
    }

    @Test
    void comfortPicksAreCappedAtThree() {
        when(trackRepository.findNearestByArtist(anyString(), anyDouble(), anyDouble(), eq(1)))
                .thenAnswer(inv -> {
                    String id = ((String) inv.getArgument(0)).replace("%", "");
                    return List.of(track(id, "rap", 0.06, 0.43)); // all on-mood
                });
        List<Map<String, String>> picks = service.comfortPicks(
                Emotion.SAD, 1.0, prefsWithArtists("A", "B", "C", "D", "E"), List.of());
        assertThat(picks).hasSize(3);
    }

    @Test
    void noPreferredArtistsYieldsNoComfortPicks() {
        assertThat(service.comfortPicks(Emotion.SAD, 1.0, null, List.of())).isEmpty();
    }

    @Test
    void returnedListIsMutableSoServiceCanSortInPlace() {
        // RecommendationService sorts the returned candidate list in place; an immutable
        // Stream.toList() throws UnsupportedOperationException there (the real 500 bug).
        List<Map<String, String>> out = service.scorePool(
                List.of(track("a", "acoustic", 0.15, 0.20), track("b", "folk", 0.18, 0.24)),
                Emotion.SAD, 1.0, null, List.of(), 5);
        assertThatCode(() -> out.sort(Comparator.comparing(m -> m.get("id"))))
                .doesNotThrowAnyException();
    }

    @Test
    void sadPoolRanksLowValenceHighest() {
        // Target SAD = (0.20,0.25). The low-valence track must outrank the happy one.
        List<Track> pool = List.of(
                track("sad1", "acoustic", 0.15, 0.20),
                track("happy1", "pop", 0.95, 0.85));
        List<Map<String, String>> out = service.scorePool(pool, Emotion.SAD, 1.0, null, List.of(), 5);

        assertThat(out).hasSize(2);
        assertThat(out.get(0).get("id")).isEqualTo("sad1");
        assertThat(Double.parseDouble(out.get(0).get("score")))
                .isGreaterThan(Double.parseDouble(out.get(1).get("score")));
        assertThat(out.get(0)).containsEntry("source", "MOOD").containsEntry("genre", "acoustic");
    }

    @Test
    void excludesRecentlyShownTracks() {
        List<Track> pool = List.of(track("sad1", "acoustic", 0.15, 0.20),
                track("sad2", "folk", 0.18, 0.24));
        List<Map<String, String>> out = service.scorePool(pool, Emotion.SAD, 1.0, null, List.of("sad1"), 5);
        assertThat(out).extracting(m -> m.get("id")).containsExactly("sad2");
    }

    @Test
    void limitCapsResults() {
        List<Track> pool = List.of(
                track("a", "acoustic", 0.15, 0.20), track("b", "folk", 0.18, 0.22),
                track("c", "blues", 0.22, 0.28));
        assertThat(service.scorePool(pool, Emotion.SAD, 1.0, null, List.of(), 2)).hasSize(2);
    }
}
