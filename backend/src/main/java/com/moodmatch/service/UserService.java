package com.moodmatch.service;

import com.moodmatch.dto.UserPreferenceRequest;
import com.moodmatch.dto.UserResponse;
import com.moodmatch.entity.User;
import com.moodmatch.entity.UserPreference;
import com.moodmatch.repository.UserPreferenceRepository;
import com.moodmatch.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final UserPreferenceRepository preferenceRepository;

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));
        return UserResponse.fromEntity(user);
    }

    @Transactional
    public UserResponse updateProfile(Long userId, UserResponse request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));

        if (request.getFirstName() != null)
            user.setFirstName(request.getFirstName());
        if (request.getLastName() != null)
            user.setLastName(request.getLastName());
        if (request.getAvatarUrl() != null)
            user.setAvatarUrl(request.getAvatarUrl());

        user = userRepository.save(user);
        return UserResponse.fromEntity(user);
    }

    @Transactional(readOnly = true)
    public UserPreference getPreferences(Long userId) {
        return preferenceRepository.findByUserId(userId)
                .orElseGet(() -> {
                    User user = userRepository.findById(userId)
                            .orElseThrow(() -> new EntityNotFoundException("User not found"));
                    return UserPreference.builder().user(user).build();
                });
    }

    @Transactional
    public UserPreference updatePreferences(Long userId, UserPreferenceRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));

        UserPreference preference = preferenceRepository.findByUserId(userId)
                .orElse(UserPreference.builder().user(user).build());

        if (request.getPreferredMusicGenres() != null) {
            preference.setPreferredMusicGenres(request.getPreferredMusicGenres());
        }
        if (request.getPreferredArtists() != null) {
            preference.setPreferredArtists(request.getPreferredArtists());
        }
        if (request.getPreferredMovieGenres() != null) {
            preference.setPreferredMovieGenres(request.getPreferredMovieGenres());
        }
        if (request.getMoodStrategy() != null) {
            preference.setMoodStrategy(request.getMoodStrategy());
        }

        return preferenceRepository.save(preference);
    }
}
