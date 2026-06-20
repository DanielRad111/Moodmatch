package com.moodmatch.repository;

import com.moodmatch.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    Optional<User> findByUsername(String username);

    boolean existsByEmail(String email);

    boolean existsByUsername(String username);

    /**
     * Finds the closest user by L2 (Euclidean) distance using pgvector's {@code <->} operator.
     *
     * <p>The {@code :embedding} parameter must be passed as a PostgreSQL vector literal, e.g.
     * {@code "[0.1,0.2,...,0.9]"::vector}. The cast is handled in the query itself so the
     * caller simply passes a plain {@code String} produced by {@link
     * com.moodmatch.service.FaceAuthService#toVectorLiteral(float[])}.
     *
     * @param embeddingLiteral raw vector literal, e.g. {@code "[0.12, -0.34, ...]"}
     * @param threshold        maximum allowed L2 distance (e.g. 0.6)
     * @return the nearest user whose face distance is below the threshold, if any
     */
    @Query(value = """
            SELECT *
            FROM users
            WHERE face_embedding IS NOT NULL
              AND (face_embedding <-> CAST(:embeddingLiteral AS vector)) < :threshold
            ORDER BY face_embedding <-> CAST(:embeddingLiteral AS vector)
            LIMIT 1
            """, nativeQuery = true)
    Optional<User> findByFaceEmbeddingNearest(
            @Param("embeddingLiteral") String embeddingLiteral,
            @Param("threshold") double threshold);

    /**
     * Returns the minimum L2 distance to any stored face embedding, for diagnostic logging.
     * Does not apply a threshold filter.
     */
    @Query(value = """
            SELECT MIN(face_embedding <-> CAST(:embeddingLiteral AS vector))
            FROM users
            WHERE face_embedding IS NOT NULL
            """, nativeQuery = true)
    Optional<Double> findMinFaceDistance(
            @Param("embeddingLiteral") String embeddingLiteral);
}
