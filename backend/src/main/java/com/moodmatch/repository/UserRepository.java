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
     * @param threshold        maximum allowed L2 distance (e.g. 0.7)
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
     * Same nearest-neighbour search as {@link #findByFaceEmbeddingNearest}, but
     * excludes a given user id. Used at registration to detect whether a face
     * already belongs to a <em>different</em> account (identity collision),
     * without matching the caller's own previously stored embedding.
     *
     * @param embeddingLiteral raw vector literal
     * @param threshold        maximum allowed L2 distance
     * @param excludeUserId    id of the user to exclude from the search (the caller)
     * @return the nearest other user within the threshold, if any
     */
    @Query(value = """
            SELECT *
            FROM users
            WHERE face_embedding IS NOT NULL
              AND id <> :excludeUserId
              AND (face_embedding <-> CAST(:embeddingLiteral AS vector)) < :threshold
            ORDER BY face_embedding <-> CAST(:embeddingLiteral AS vector)
            LIMIT 1
            """, nativeQuery = true)
    Optional<User> findByFaceEmbeddingNearestExcludingUser(
            @Param("embeddingLiteral") String embeddingLiteral,
            @Param("threshold") double threshold,
            @Param("excludeUserId") Long excludeUserId);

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
