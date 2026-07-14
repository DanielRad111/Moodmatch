package com.moodmatch.service;

import com.moodmatch.dto.RecommendationResponse;
import com.moodmatch.entity.EmotionRecord;
import com.moodmatch.entity.MovieRecommendation;
import com.moodmatch.entity.MusicRecommendation;
import com.moodmatch.entity.Recommendation;
import com.moodmatch.entity.User;
import com.moodmatch.entity.UserPreference;
import com.moodmatch.enums.Emotion;
import com.moodmatch.enums.MoodStrategy;
import com.moodmatch.enums.RecommendationFeedback;
import com.moodmatch.enums.RecommendationType;
import com.moodmatch.repository.EmotionRecordRepository;
import com.moodmatch.repository.RecommendationRepository;
import com.moodmatch.repository.TrackRepository;
import com.moodmatch.repository.UserPreferenceRepository;
import com.moodmatch.repository.UserRepository;
import com.moodmatch.service.external.SpotifyService;
import com.moodmatch.service.external.TmdbService;
import com.moodmatch.service.external.TrackLibraryService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link RecommendationService} — the recommendation pipeline:
 * mood-strategy selection, confidence normalization, the greedy artist-diversity
 * guardrail, and the adaptive feedback loop.
 *
 * <p>The service adds {@code Math.random()*0.01} noise to each hybrid score, so the
 * tests are written to be insensitive to it: ordering/diversity cases keep score
 * gaps far larger than the noise, and strategy/confidence cases assert on the
 * arguments passed to collaborators rather than on scores.
 */
@ExtendWith(MockitoExtension.class)
class RecommendationServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long EMO_ID = 10L;

    @Mock private RecommendationRepository recommendationRepository;
    @Mock private EmotionRecordRepository emotionRecordRepository;
    @Mock private UserRepository userRepository;
    @Mock private UserPreferenceRepository userPreferenceRepository;
    @Mock private SpotifyService spotifyService;
    @Mock private TmdbService tmdbService;
    @Mock private TrackLibraryService trackLibraryService;
    @Mock private TrackRepository trackRepository;

    @InjectMocks private RecommendationService recommendationService;

    private final User user = User.builder().id(USER_ID).email("u@e.com").username("u").build();

    // ---- fixtures -------------------------------------------------------

    private EmotionRecord emotionRecord(Emotion emotion, Double confidencePct) {
        return EmotionRecord.builder().id(EMO_ID).emotion(emotion).confidence(confidencePct).build();
    }

    private UserPreference prefs(MoodStrategy strategy) {
        return UserPreference.builder().moodStrategy(strategy).build();
    }

    private Map<String, String> track(String id, String artist, String score) {
        Map<String, String> m = new HashMap<>();
        m.put("id", id);
        m.put("artist", artist);
        m.put("title", "Title-" + id);
        m.put("genre", "pop");
        m.put("thumbnail", "thumb");
        m.put("score", score);
        return m;
    }

    /** Stubs the full happy-path collaborator chain for generateRecommendations. */
    private void stubGenerate(EmotionRecord record, UserPreference preference,
                              List<Map<String, String>> music, List<Map<String, String>> movies) {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(emotionRecordRepository.findById(EMO_ID)).thenReturn(Optional.of(record));
        when(userPreferenceRepository.findByUserId(USER_ID)).thenReturn(Optional.ofNullable(preference));
        when(recommendationRepository.findByUserIdAndCreatedAtAfterOrderByCreatedAtDesc(eq(USER_ID), any(), any()))
                .thenReturn(Page.empty());
        // Service sorts the music pool in place, so it must receive a mutable list.
        when(trackLibraryService.getRecommendations(any(), anyDouble(), any(), eq(20), any()))
                .thenReturn(new ArrayList<>(music));
        lenient().when(spotifyService.fetchThumbnails(any())).thenReturn(java.util.Map.of());
        when(tmdbService.getRecommendations(any(), anyDouble(), any(), eq(5), any())).thenReturn(movies);
        when(recommendationRepository.save(any(Recommendation.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    // =====================================================================
    // Mood strategy
    // =====================================================================

    @Nested
    @DisplayName("mood strategy")
    class Strategy {

        @Test
        @DisplayName("REGULATION up-shifts SAD to HAPPY for both music and movie pools")
        void regulationSadBecomesHappy() {
            stubGenerate(emotionRecord(Emotion.SAD, 70.0), prefs(MoodStrategy.REGULATION),
                    List.of(track("s1", "A", "0.8")), List.of());

            recommendationService.generateRecommendations(USER_ID, EMO_ID);

            ArgumentCaptor<Emotion> music = ArgumentCaptor.forClass(Emotion.class);
            ArgumentCaptor<Emotion> movie = ArgumentCaptor.forClass(Emotion.class);
            verify(trackLibraryService).getRecommendations(music.capture(), anyDouble(), any(), eq(20), any());
            verify(tmdbService).getRecommendations(movie.capture(), anyDouble(), any(), eq(5), any());

            assertThat(music.getValue()).isEqualTo(Emotion.HAPPY);
            assertThat(movie.getValue()).isEqualTo(Emotion.HAPPY);
        }

        @Test
        @DisplayName("REGULATION up-shifts ANGRY to NEUTRAL")
        void regulationAngryBecomesNeutral() {
            stubGenerate(emotionRecord(Emotion.ANGRY, 70.0), prefs(MoodStrategy.REGULATION),
                    List.of(track("s1", "A", "0.8")), List.of());

            recommendationService.generateRecommendations(USER_ID, EMO_ID);

            ArgumentCaptor<Emotion> emo = ArgumentCaptor.forClass(Emotion.class);
            verify(trackLibraryService).getRecommendations(emo.capture(), anyDouble(), any(), eq(20), any());
            assertThat(emo.getValue()).isEqualTo(Emotion.NEUTRAL);
        }

        @Test
        @DisplayName("MATCHING leaves the detected emotion unchanged")
        void matchingKeepsEmotion() {
            stubGenerate(emotionRecord(Emotion.SAD, 70.0), prefs(MoodStrategy.MATCHING),
                    List.of(track("s1", "A", "0.8")), List.of());

            recommendationService.generateRecommendations(USER_ID, EMO_ID);

            ArgumentCaptor<Emotion> emo = ArgumentCaptor.forClass(Emotion.class);
            verify(trackLibraryService).getRecommendations(emo.capture(), anyDouble(), any(), eq(20), any());
            assertThat(emo.getValue()).isEqualTo(Emotion.SAD);
        }

        @Test
        @DisplayName("no preferences leaves the detected emotion unchanged")
        void noPrefsKeepsEmotion() {
            stubGenerate(emotionRecord(Emotion.FEAR, 70.0), null,
                    List.of(track("s1", "A", "0.8")), List.of());

            recommendationService.generateRecommendations(USER_ID, EMO_ID);

            ArgumentCaptor<Emotion> emo = ArgumentCaptor.forClass(Emotion.class);
            verify(trackLibraryService).getRecommendations(emo.capture(), anyDouble(), any(), eq(20), any());
            assertThat(emo.getValue()).isEqualTo(Emotion.FEAR);
        }
    }

    // =====================================================================
    // Confidence normalization
    // =====================================================================

    @Nested
    @DisplayName("confidence normalization")
    class Confidence {

        @Test
        @DisplayName("percent-stored confidence is normalized to 0.0-1.0")
        void normalizesPercent() {
            stubGenerate(emotionRecord(Emotion.HAPPY, 80.0), null,
                    List.of(track("s1", "A", "0.8")), List.of());

            recommendationService.generateRecommendations(USER_ID, EMO_ID);

            ArgumentCaptor<Double> conf = ArgumentCaptor.forClass(Double.class);
            verify(trackLibraryService).getRecommendations(any(), conf.capture(), any(), eq(20), any());
            assertThat(conf.getValue()).isCloseTo(0.8, within(1e-9));
        }

        @Test
        @DisplayName("null confidence defaults to 0.5")
        void nullDefaultsToHalf() {
            stubGenerate(emotionRecord(Emotion.HAPPY, null), null,
                    List.of(track("s1", "A", "0.8")), List.of());

            recommendationService.generateRecommendations(USER_ID, EMO_ID);

            ArgumentCaptor<Double> conf = ArgumentCaptor.forClass(Double.class);
            verify(trackLibraryService).getRecommendations(any(), conf.capture(), any(), eq(20), any());
            assertThat(conf.getValue()).isCloseTo(0.5, within(1e-9));
        }

        @Test
        @DisplayName("confidence above 100% is capped at 1.0")
        void cappedAtOne() {
            stubGenerate(emotionRecord(Emotion.HAPPY, 150.0), null,
                    List.of(track("s1", "A", "0.8")), List.of());

            recommendationService.generateRecommendations(USER_ID, EMO_ID);

            ArgumentCaptor<Double> conf = ArgumentCaptor.forClass(Double.class);
            verify(trackLibraryService).getRecommendations(any(), conf.capture(), any(), eq(20), any());
            assertThat(conf.getValue()).isCloseTo(1.0, within(1e-9));
        }
    }

    // =====================================================================
    // Diversity guardrail
    // =====================================================================

    @Nested
    @DisplayName("diversity guardrail")
    class Diversity {

        @Test
        @DisplayName("keeps at most one track per artist in the final five")
        void maxOneTrackPerArtist() {
            // Three tracks by "A" plus five other artists. Scores are spaced well
            // beyond the 0.01 noise so ordering is deterministic.
            List<Map<String, String>> music = List.of(
                    track("a1", "A", "0.90"),
                    track("a2", "A", "0.85"),
                    track("a3", "A", "0.80"),
                    track("b1", "B", "0.70"),
                    track("c1", "C", "0.60"),
                    track("d1", "D", "0.50"),
                    track("e1", "E", "0.40"),
                    track("f1", "F", "0.30"));
            stubGenerate(emotionRecord(Emotion.HAPPY, 90.0), null, music, List.of());

            recommendationService.generateRecommendations(USER_ID, EMO_ID);

            ArgumentCaptor<Recommendation> saved = ArgumentCaptor.forClass(Recommendation.class);
            verify(recommendationRepository, org.mockito.Mockito.atLeastOnce()).save(saved.capture());

            List<String> savedArtists = saved.getAllValues().stream()
                    .filter(r -> r instanceof MusicRecommendation)
                    .map(r -> ((MusicRecommendation) r).getArtist())
                    .toList();

            assertThat(savedArtists)
                    .as("exactly five tracks, all from distinct artists")
                    .hasSize(5)
                    .doesNotHaveDuplicates()
                    .containsExactly("A", "B", "C", "D", "E"); // highest-scored A wins its slot
        }
    }

    // =====================================================================
    // Not-found guards
    // =====================================================================

    @Nested
    @DisplayName("not-found guards")
    class NotFound {

        @Test
        @DisplayName("missing user throws EntityNotFoundException")
        void userMissing() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> recommendationService.generateRecommendations(USER_ID, EMO_ID))
                    .isInstanceOf(EntityNotFoundException.class)
                    .hasMessageContaining("User not found");
        }

        @Test
        @DisplayName("missing emotion record throws EntityNotFoundException")
        void emotionRecordMissing() {
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(emotionRecordRepository.findById(EMO_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> recommendationService.generateRecommendations(USER_ID, EMO_ID))
                    .isInstanceOf(EntityNotFoundException.class)
                    .hasMessageContaining("Emotion record not found");
        }
    }

    // =====================================================================
    // Feedback + adaptive loop
    // =====================================================================

    @Nested
    @DisplayName("submitFeedback")
    class Feedback {

        @Test
        @DisplayName("rejects feedback on a recommendation owned by another user")
        void rejectsForeignRecommendation() {
            User other = User.builder().id(999L).build();
            Recommendation rec = MusicRecommendation.builder().user(other).title("t").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));

            assertThatThrownBy(() ->
                    recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.LIKED))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("does not belong to this user");

            verify(recommendationRepository, never()).save(any());
        }

        @Test
        @DisplayName("a LIKED music track raises the matrix weight for its genre/emotion")
        void musicLikedUpdatesMatrix() {
            EmotionRecord record = emotionRecord(Emotion.HAPPY, 80.0);
            MusicRecommendation rec = MusicRecommendation.builder()
                    .user(user).emotionRecord(record).genre("pop").title("t").artist("A").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));

            try (MockedStatic<EmotionContentMatrix> matrix = mockStatic(EmotionContentMatrix.class)) {
                recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.LIKED);

                matrix.verify(() ->
                        EmotionContentMatrix.updateMatrixWeightOnFeedback(Emotion.HAPPY, "pop", true));
            }

            assertThat(rec.getFeedback()).isEqualTo(RecommendationFeedback.LIKED);
            verify(recommendationRepository).save(rec);
        }

        @Test
        @DisplayName("a DISLIKED music track lowers the matrix weight (isPositive=false)")
        void musicDislikedUpdatesMatrix() {
            EmotionRecord record = emotionRecord(Emotion.SAD, 80.0);
            MusicRecommendation rec = MusicRecommendation.builder()
                    .user(user).emotionRecord(record).genre("emo").title("t").artist("A").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));

            try (MockedStatic<EmotionContentMatrix> matrix = mockStatic(EmotionContentMatrix.class)) {
                recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.DISLIKED);

                matrix.verify(() ->
                        EmotionContentMatrix.updateMatrixWeightOnFeedback(Emotion.SAD, "emo", false));
            }
        }

        @Test
        @DisplayName("movie feedback does not touch the matrix")
        void movieFeedbackDoesNotUpdateMatrix() {
            Recommendation rec = MovieRecommendation.builder()
                    .user(user).emotionRecord(emotionRecord(Emotion.HAPPY, 80.0))
                    .title("t").director("d").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));

            try (MockedStatic<EmotionContentMatrix> matrix = mockStatic(EmotionContentMatrix.class)) {
                recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.LIKED);

                matrix.verify(() ->
                        EmotionContentMatrix.updateMatrixWeightOnFeedback(any(), any(), anyBoolean()), never());
            }
        }

        @Test
        @DisplayName("music with no genre does not touch the matrix")
        void musicWithoutGenreDoesNotUpdateMatrix() {
            MusicRecommendation rec = MusicRecommendation.builder()
                    .user(user).emotionRecord(emotionRecord(Emotion.HAPPY, 80.0))
                    .genre(null).title("t").artist("A").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));

            try (MockedStatic<EmotionContentMatrix> matrix = mockStatic(EmotionContentMatrix.class)) {
                recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.LIKED);

                matrix.verify(() ->
                        EmotionContentMatrix.updateMatrixWeightOnFeedback(any(), any(), anyBoolean()), never());
            }

            assertThat(rec.getFeedback()).isEqualTo(RecommendationFeedback.LIKED);
        }

        @Test
        @DisplayName("LIKED music adds +0.05 personal adjustment for EMOTION:genre and saves prefs")
        void musicLikedWritesPersonalAdjustment() {
            EmotionRecord record = emotionRecord(Emotion.HAPPY, 80.0);
            MusicRecommendation rec = MusicRecommendation.builder()
                    .user(user).emotionRecord(record).genre("pop").title("t").artist("A").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));
            UserPreference prefs = UserPreference.builder().user(user).build();
            when(userPreferenceRepository.findByUserId(USER_ID)).thenReturn(Optional.of(prefs));

            try (MockedStatic<EmotionContentMatrix> matrix = mockStatic(EmotionContentMatrix.class)) {
                matrix.when(() -> EmotionContentMatrix.normalizeGenre(anyString())).thenCallRealMethod();
                recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.LIKED);
            }

            ArgumentCaptor<UserPreference> saved = ArgumentCaptor.forClass(UserPreference.class);
            verify(userPreferenceRepository).save(saved.capture());
            assertThat(saved.getValue().getPersonalAdjustments())
                    .containsEntry("HAPPY:pop", 0.05);
        }

        @Test
        @DisplayName("DISLIKED music subtracts 0.05 personal adjustment")
        void musicDislikedWritesNegativeAdjustment() {
            EmotionRecord record = emotionRecord(Emotion.SAD, 80.0);
            MusicRecommendation rec = MusicRecommendation.builder()
                    .user(user).emotionRecord(record).genre("emo").title("t").artist("A").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));
            UserPreference prefs = UserPreference.builder().user(user).build();
            when(userPreferenceRepository.findByUserId(USER_ID)).thenReturn(Optional.of(prefs));

            try (MockedStatic<EmotionContentMatrix> matrix = mockStatic(EmotionContentMatrix.class)) {
                matrix.when(() -> EmotionContentMatrix.normalizeGenre(anyString())).thenCallRealMethod();
                recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.DISLIKED);
            }

            ArgumentCaptor<UserPreference> saved = ArgumentCaptor.forClass(UserPreference.class);
            verify(userPreferenceRepository).save(saved.capture());
            assertThat(saved.getValue().getPersonalAdjustments())
                    .containsEntry("SAD:emo", -0.05);
        }

        @Test
        @DisplayName("hyphenated genre writes the personal key under its normalized spelling")
        void hyphenatedGenreWritesNormalizedPersonalKey() {
            EmotionRecord record = emotionRecord(Emotion.HAPPY, 80.0);
            MusicRecommendation rec = MusicRecommendation.builder()
                    .user(user).emotionRecord(record).genre("hip-hop").title("t").artist("A").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));
            UserPreference prefs = UserPreference.builder().user(user).build();
            when(userPreferenceRepository.findByUserId(USER_ID)).thenReturn(Optional.of(prefs));

            try (MockedStatic<EmotionContentMatrix> matrix = mockStatic(EmotionContentMatrix.class)) {
                matrix.when(() -> EmotionContentMatrix.normalizeGenre("hip-hop")).thenReturn("hip hop");
                recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.LIKED);
            }

            ArgumentCaptor<UserPreference> saved = ArgumentCaptor.forClass(UserPreference.class);
            verify(userPreferenceRepository).save(saved.capture());
            assertThat(saved.getValue().getPersonalAdjustments())
                    .containsEntry("HAPPY:hip hop", 0.05);
        }

        @Test
        @DisplayName("repeated likes accumulate on the same EMOTION:genre key")
        void personalAdjustmentAccumulates() {
            EmotionRecord record = emotionRecord(Emotion.HAPPY, 80.0);
            MusicRecommendation rec = MusicRecommendation.builder()
                    .user(user).emotionRecord(record).genre("pop").title("t").artist("A").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));
            UserPreference prefs = UserPreference.builder().user(user).build();
            prefs.getPersonalAdjustments().put("HAPPY:pop", 0.05);
            when(userPreferenceRepository.findByUserId(USER_ID)).thenReturn(Optional.of(prefs));

            try (MockedStatic<EmotionContentMatrix> matrix = mockStatic(EmotionContentMatrix.class)) {
                matrix.when(() -> EmotionContentMatrix.normalizeGenre(anyString())).thenCallRealMethod();
                recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.LIKED);
            }

            assertThat(prefs.getPersonalAdjustments()).containsEntry("HAPPY:pop", 0.10);
        }

        @Test
        @DisplayName("creates a UserPreference when the user has none")
        void createsPrefsWhenAbsent() {
            EmotionRecord record = emotionRecord(Emotion.HAPPY, 80.0);
            MusicRecommendation rec = MusicRecommendation.builder()
                    .user(user).emotionRecord(record).genre("pop").title("t").artist("A").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));
            when(userPreferenceRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

            try (MockedStatic<EmotionContentMatrix> matrix = mockStatic(EmotionContentMatrix.class)) {
                matrix.when(() -> EmotionContentMatrix.normalizeGenre(anyString())).thenCallRealMethod();
                recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.LIKED);
            }

            ArgumentCaptor<UserPreference> saved = ArgumentCaptor.forClass(UserPreference.class);
            verify(userPreferenceRepository).save(saved.capture());
            assertThat(saved.getValue().getUser()).isEqualTo(user);
            assertThat(saved.getValue().getPersonalAdjustments()).containsEntry("HAPPY:pop", 0.05);
        }

        @Test
        @DisplayName("movie feedback does not write personal adjustments")
        void movieFeedbackWritesNoPersonalAdjustment() {
            Recommendation rec = MovieRecommendation.builder()
                    .user(user).emotionRecord(emotionRecord(Emotion.HAPPY, 80.0))
                    .title("t").director("d").build();
            when(recommendationRepository.findById(5L)).thenReturn(Optional.of(rec));

            try (MockedStatic<EmotionContentMatrix> matrix = mockStatic(EmotionContentMatrix.class)) {
                matrix.when(() -> EmotionContentMatrix.normalizeGenre(anyString())).thenCallRealMethod();
                recommendationService.submitFeedback(USER_ID, 5L, RecommendationFeedback.LIKED);
            }

            verify(userPreferenceRepository, never()).save(any());
        }
    }
}
