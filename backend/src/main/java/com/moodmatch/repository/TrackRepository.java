package com.moodmatch.repository;

import com.moodmatch.entity.Track;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TrackRepository extends JpaRepository<Track, Long> {

    /**
     * Random sample of tracks inside a valence/energy bounding box. Sampling
     * (rather than nearest-to-target) keeps recommendations varied across
     * sessions: the box guarantees mood fit, AudioMoodScorer ranks the sample.
     */
    @Query(value = """
            SELECT * FROM tracks
            WHERE valence BETWEEN :vmin AND :vmax AND energy BETWEEN :emin AND :emax
            ORDER BY random()
            LIMIT :lim
            """, nativeQuery = true)
    List<Track> sampleInBox(@Param("vmin") double vmin, @Param("vmax") double vmax,
                            @Param("emin") double emin, @Param("emax") double emax,
                            @Param("lim") int lim);

    /**
     * A preferred artist's tracks, ordered by mood distance to the target
     * (same weights as findNearestInBox). Used to pick the artist's
     * best-fitting song for the current emotion.
     */
    @Query(value = """
            SELECT * FROM tracks
            WHERE artist_name ILIKE :artist
            ORDER BY (0.6 * power(valence - :tv, 2) + 0.4 * power(energy - :te, 2)) ASC
            LIMIT :lim
            """, nativeQuery = true)
    List<Track> findNearestByArtist(@Param("artist") String artist, @Param("tv") double tv,
                                    @Param("te") double te, @Param("lim") int lim);

    /** For caching an enriched thumbnail back onto the source row. */
    Optional<Track> findByTrackId(String trackId);
}
