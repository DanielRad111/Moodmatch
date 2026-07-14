package com.moodmatch.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "tracks", indexes = {
        @Index(name = "idx_tracks_valence", columnList = "valence"),
        @Index(name = "idx_tracks_energy", columnList = "energy"),
        @Index(name = "idx_tracks_genre", columnList = "genre"),
        @Index(name = "idx_tracks_track_id", columnList = "track_id", unique = true)
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Track {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "track_id", nullable = false, unique = true)
    private String trackId;

    @Column(name = "track_name", columnDefinition = "TEXT")
    private String trackName;

    @Column(name = "artist_name", columnDefinition = "TEXT")
    private String artistName;

    private String genre;

    private double valence;
    private double energy;
    private double danceability;
    private double acousticness;
    private double tempo;
    private int popularity;

    @Column(name = "thumbnail_url")
    private String thumbnailUrl;
}
