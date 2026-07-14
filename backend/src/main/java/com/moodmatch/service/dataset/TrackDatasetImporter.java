package com.moodmatch.service.dataset;

import com.moodmatch.entity.Track;
import com.moodmatch.repository.TrackRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class TrackDatasetImporter implements ApplicationRunner {

    private static final int BATCH = 2000;
    private static final String INSERT =
            "INSERT INTO tracks (track_id, track_name, artist_name, genre, valence, energy, " +
            "danceability, acousticness, tempo, popularity) VALUES (?,?,?,?,?,?,?,?,?,?) " +
            "ON CONFLICT (track_id) DO NOTHING";

    private final TrackRepository trackRepository;
    private final JdbcTemplate jdbcTemplate;

    @Value("${app.dataset.path:/data/spotify_data.csv}")
    private String datasetPath;
    @Value("${app.dataset.import-enabled:true}")
    private boolean importEnabled;

    @Override
    public void run(ApplicationArguments args) {
        if (!importEnabled) { log.info("Dataset import disabled"); return; }
        if (trackRepository.count() > 0) {
            log.info("tracks table already populated ({} rows) — skipping import", trackRepository.count());
            return;
        }
        Path path = Path.of(datasetPath);
        if (!Files.exists(path)) {
            log.warn("Dataset CSV not found at {} — skipping import (music will be empty)", datasetPath);
            return;
        }
        long imported = 0, skipped = 0;
        List<Track> batch = new ArrayList<>(BATCH);
        try (Reader reader = Files.newBufferedReader(path);
             CSVParser parser = CSVParser.parse(reader,
                     CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).setAllowMissingColumnNames(true).build())) {
            for (CSVRecord record : parser) {
                Optional<Track> t = TrackCsvMapper.fromRecord(record);
                if (t.isEmpty()) { skipped++; continue; }
                batch.add(t.get());
                if (batch.size() >= BATCH) { flush(batch); imported += batch.size(); batch.clear(); }
            }
            if (!batch.isEmpty()) { flush(batch); imported += batch.size(); }
        } catch (Exception e) {
            log.error("Dataset import failed after {} rows: {}", imported, e.getMessage());
            return;
        }
        log.info("Dataset import complete: {} tracks imported, {} rows skipped", imported, skipped);
    }

    private void flush(List<Track> batch) {
        jdbcTemplate.batchUpdate(INSERT, batch, batch.size(), (ps, t) -> {
            ps.setString(1, t.getTrackId());
            ps.setString(2, t.getTrackName());
            ps.setString(3, t.getArtistName());
            ps.setString(4, t.getGenre());
            ps.setDouble(5, t.getValence());
            ps.setDouble(6, t.getEnergy());
            ps.setDouble(7, t.getDanceability());
            ps.setDouble(8, t.getAcousticness());
            ps.setDouble(9, t.getTempo());
            ps.setInt(10, t.getPopularity());
        });
    }
}
