package com.moodmatch.service;

import com.moodmatch.dto.UserPreferenceRequest;
import com.moodmatch.entity.User;
import com.moodmatch.entity.UserPreference;
import com.moodmatch.enums.MoodStrategy;
import com.moodmatch.repository.UserPreferenceRepository;
import com.moodmatch.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link UserService}. All collaborators are mocked; no Spring
 * context, database, or network is involved.
 */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private UserPreferenceRepository preferenceRepository;

    @InjectMocks
    private UserService userService;

    private static final Long USER_ID = 1L;

    @Test
    @DisplayName("updatePreferences persists the mood strategy sent by the client")
    void updatePreferencesPersistsMoodStrategy() {
        User user = User.builder().id(USER_ID).build();
        UserPreference existing = UserPreference.builder().user(user).build();
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(preferenceRepository.findByUserId(USER_ID)).thenReturn(Optional.of(existing));
        when(preferenceRepository.save(any(UserPreference.class))).thenAnswer(inv -> inv.getArgument(0));

        UserPreferenceRequest request = UserPreferenceRequest.builder()
                .moodStrategy(MoodStrategy.REGULATION)
                .build();
        userService.updatePreferences(USER_ID, request);

        ArgumentCaptor<UserPreference> saved = ArgumentCaptor.forClass(UserPreference.class);
        verify(preferenceRepository).save(saved.capture());
        assertThat(saved.getValue().getMoodStrategy()).isEqualTo(MoodStrategy.REGULATION);
    }

    @Test
    @DisplayName("updatePreferences leaves the strategy untouched when the field is absent")
    void updatePreferencesKeepsStrategyWhenAbsent() {
        User user = User.builder().id(USER_ID).build();
        UserPreference existing = UserPreference.builder().user(user).build();
        existing.setMoodStrategy(MoodStrategy.REGULATION);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(preferenceRepository.findByUserId(USER_ID)).thenReturn(Optional.of(existing));
        when(preferenceRepository.save(any(UserPreference.class))).thenAnswer(inv -> inv.getArgument(0));

        UserPreferenceRequest request = UserPreferenceRequest.builder()
                .preferredArtists(List.of("Radiohead"))
                .build();
        userService.updatePreferences(USER_ID, request);

        ArgumentCaptor<UserPreference> saved = ArgumentCaptor.forClass(UserPreference.class);
        verify(preferenceRepository).save(saved.capture());
        assertThat(saved.getValue().getMoodStrategy()).isEqualTo(MoodStrategy.REGULATION);
        assertThat(saved.getValue().getPreferredArtists()).containsExactly("Radiohead");
    }
}
