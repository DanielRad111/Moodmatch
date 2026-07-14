package com.moodmatch.service.dataset;

import com.moodmatch.entity.Track;
import org.apache.commons.csv.CSVRecord;

import java.util.Optional;

/** Maps a dataset CSV record (by header name) to a Track. The leading unnamed
 *  index column is simply never referenced. */
public final class TrackCsvMapper {

    private TrackCsvMapper() {}

    public static Optional<Track> fromRecord(CSVRecord r) {
        try {
            String trackId = r.get("track_id");
            if (trackId == null || trackId.isBlank()) return Optional.empty();
            Track track = Track.builder()
                    .trackId(trackId.trim())
                    .trackName(r.get("track_name"))
                    .artistName(r.get("artist_name"))
                    .genre(r.get("genre"))
                    .valence(Double.parseDouble(r.get("valence")))
                    .energy(Double.parseDouble(r.get("energy")))
                    .danceability(Double.parseDouble(r.get("danceability")))
                    .acousticness(Double.parseDouble(r.get("acousticness")))
                    .tempo(Double.parseDouble(r.get("tempo")))
                    .popularity((int) Double.parseDouble(r.get("popularity")))
                    .build();
            return Optional.of(track);
        } catch (IllegalArgumentException | NullPointerException e) {
            return Optional.empty(); // malformed/missing field → skip
        }
    }
}
