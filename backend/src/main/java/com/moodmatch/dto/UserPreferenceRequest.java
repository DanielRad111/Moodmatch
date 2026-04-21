package com.moodmatch.dto;

import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserPreferenceRequest {
    private List<String> preferredMusicGenres;
    private List<String> preferredArtists;
    private List<String> preferredMovieGenres;
}
