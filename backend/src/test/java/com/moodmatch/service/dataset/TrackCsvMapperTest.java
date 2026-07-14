package com.moodmatch.service.dataset;

import com.moodmatch.entity.Track;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class TrackCsvMapperTest {

    private static final String HEADER =
            ",artist_name,track_name,track_id,popularity,year,genre,danceability,energy,key,loudness,mode,speechiness,acousticness,instrumentalness,liveness,valence,tempo,duration_ms,time_signature";

    private CSVRecord parseFirst(String csv) throws Exception {
        try (CSVParser p = CSVParser.parse(new StringReader(csv),
                CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).setAllowMissingColumnNames(true).build())) {
            return p.getRecords().get(0);
        }
    }

    @Test
    void mapsTheSampleRow() throws Exception {
        String row = "0,Jason Mraz,I Won't Give Up,53QF56cjZA9RTuuMZDrSA6,68,2012,acoustic,0.483,0.303,4,-10.058,1,0.0429,0.694,0.0,0.115,0.139,133.406,240166,3";
        Optional<Track> t = TrackCsvMapper.fromRecord(parseFirst(HEADER + "\n" + row));

        assertThat(t).isPresent();
        Track track = t.get();
        assertThat(track.getTrackId()).isEqualTo("53QF56cjZA9RTuuMZDrSA6");
        assertThat(track.getTrackName()).isEqualTo("I Won't Give Up");
        assertThat(track.getArtistName()).isEqualTo("Jason Mraz");
        assertThat(track.getGenre()).isEqualTo("acoustic");
        assertThat(track.getValence()).isCloseTo(0.139, within(1e-9));
        assertThat(track.getEnergy()).isCloseTo(0.303, within(1e-9));
        assertThat(track.getDanceability()).isCloseTo(0.483, within(1e-9));
        assertThat(track.getAcousticness()).isCloseTo(0.694, within(1e-9));
        assertThat(track.getTempo()).isCloseTo(133.406, within(1e-9));
        assertThat(track.getPopularity()).isEqualTo(68);
    }

    @Test
    void skipsRowWithMalformedNumber() throws Exception {
        String row = "1,Artist,Title,someid,notanumber,2012,pop,0.4,0.5,4,-5,1,0.04,0.6,0.0,0.1,0.7,120.0,200000,4";
        assertThat(TrackCsvMapper.fromRecord(parseFirst(HEADER + "\n" + row))).isEmpty();
    }

    @Test
    void handlesCommaInsideQuotedName() throws Exception {
        String row = "2,\"Tyler, The Creator\",\"Hello, Goodbye\",abc123,50,2019,rap,0.6,0.7,4,-5,1,0.04,0.2,0.0,0.1,0.8,120.0,200000,4";
        Optional<Track> t = TrackCsvMapper.fromRecord(parseFirst(HEADER + "\n" + row));
        assertThat(t).isPresent();
        assertThat(t.get().getArtistName()).isEqualTo("Tyler, The Creator");
        assertThat(t.get().getTrackName()).isEqualTo("Hello, Goodbye");
    }
}
