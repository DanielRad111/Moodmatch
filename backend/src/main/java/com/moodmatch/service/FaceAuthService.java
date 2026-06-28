package com.moodmatch.service;

import com.moodmatch.dto.AuthResponse;
import com.moodmatch.dto.FaceAuthRequest;
import com.moodmatch.dto.FaceEmbeddingResponse;
import com.moodmatch.dto.UserResponse;
import com.moodmatch.entity.User;
import com.moodmatch.repository.UserRepository;
import com.moodmatch.security.JwtTokenProvider;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.Map;

/**
 * Handles biometric (facial) registration and login.
 *
 * <p>Flow:
 * <ol>
 *   <li>Receive Base64 image from the controller.</li>
 *   <li>Forward it to the Python AI microservice ({@code /extract-face}) via WebClient.</li>
 *   <li>Receive the 512-d ArcFace embedding.</li>
 *   <li><b>Register:</b> persist the embedding on the authenticated user's record.</li>
 *   <li><b>Login:</b> query pgvector for the nearest neighbour below the L2 threshold.</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FaceAuthService {

    // -----------------------------------------------------------------------
    // L2 distance threshold for normalized (unit-vector) ArcFace-512 embeddings.
    // With normed_embedding, distances are bounded to [0, 2]:
    //   Same person, good conditions  → ~0.1 – 0.4
    //   Same person, poor lighting    → ~0.3 – 0.6
    //   Different people              → ~0.7 – 1.5+
    // 0.7 gives a good balance between security and usability.
    // -----------------------------------------------------------------------
    private static final double L2_THRESHOLD = 0.7;

    private final UserRepository userRepository;
    private final JwtTokenProvider tokenProvider;
    private final WebClient.Builder webClientBuilder;

    @Value("${app.ai-service.base-url}")
    private String aiServiceBaseUrl;

    // -----------------------------------------------------------------------
    // Public API
    // -----------------------------------------------------------------------

    /**
     * Registers a face for an already-authenticated user (identified by userId).
     * Replaces any previously stored embedding.
     *
     * @param userId      the authenticated user's ID (from JWT principal)
     * @param request     contains the Base64-encoded image
     * @return updated {@link AuthResponse} with a fresh token pair
     */
    @Transactional
    public AuthResponse registerFace(Long userId, FaceAuthRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found: " + userId));

        float[] embedding = extractEmbeddingFromAiService(request.getImageBase64());

        // Identity-collision guard: reject if this face is already close to a
        // DIFFERENT account. Without this, two similar faces (or the same person
        // enrolling twice) could later log in as the wrong user, since loginFace
        // picks the global nearest neighbour. Self is excluded so re-registration
        // with one's own face still works.
        String vectorLiteral = toVectorLiteral(embedding);
        userRepository.findByFaceEmbeddingNearestExcludingUser(vectorLiteral, L2_THRESHOLD, userId)
                .ifPresent(other -> {
                    log.warn("Face registration blocked for user id={}: collides with user id={}",
                            userId, other.getId());
                    throw new IllegalArgumentException(
                            "This face is already registered to another account.");
                });

        user.setFaceEmbedding(embedding);
        userRepository.save(user);

        log.info("Face registered for user id={}", userId);

        String accessToken  = tokenProvider.generateAccessToken(userId);
        String refreshToken = tokenProvider.generateRefreshToken(userId);
        return AuthResponse.of(accessToken, refreshToken,
                tokenProvider.getAccessTokenExpirationMs(), UserResponse.fromEntity(user));
    }

    /**
     * Attempts face-based login.
     *
     * @param request contains the Base64-encoded image
     * @return {@link AuthResponse} for the matched user
     * @throws IllegalArgumentException when no face is matched within the threshold
     */
    @Transactional(readOnly = true)
    public AuthResponse loginFace(FaceAuthRequest request) {
        float[] embedding = extractEmbeddingFromAiService(request.getImageBase64());

        String vectorLiteral = toVectorLiteral(embedding);

        // Log the actual closest distance for threshold tuning
        userRepository.findMinFaceDistance(vectorLiteral)
                .ifPresentOrElse(
                        dist -> log.info("Face login: nearest L2 distance in DB = {}", dist),
                        () -> log.warn("Face login: no stored face embeddings found in DB")
                );

        User user = userRepository
                .findByFaceEmbeddingNearest(vectorLiteral, L2_THRESHOLD)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Face not recognised. Please ensure good lighting and try again."));

        log.info("Face login successful for user id={}", user.getId());

        String accessToken  = tokenProvider.generateAccessToken(user.getId());
        String refreshToken = tokenProvider.generateRefreshToken(user.getId());
        return AuthResponse.of(accessToken, refreshToken,
                tokenProvider.getAccessTokenExpirationMs(), UserResponse.fromEntity(user));
    }

    /**
     * Removes the authenticated user's stored face embedding (e.g. GDPR erasure
     * of biometric data, or to re-enrol from scratch).
     *
     * @param userId the authenticated user's ID (from JWT principal)
     * @throws EntityNotFoundException  when the user does not exist
     * @throws IllegalArgumentException when no face is currently registered
     */
    @Transactional
    public void deleteFace(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException("User not found: " + userId));

        if (user.getFaceEmbedding() == null) {
            throw new IllegalArgumentException("No face is registered for this account.");
        }

        user.setFaceEmbedding(null);
        userRepository.save(user);
        log.info("Face embedding deleted for user id={}", userId);
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    /**
     * Calls the Python AI microservice synchronously and returns the 512-d embedding.
     *
     * @param imageBase64 raw Base64 string (data-URI prefix allowed; the AI service strips it)
     * @return float array of length 512
     */
    // Package-private (not private) so unit tests can stub the network call via a
    // Mockito spy without faking the WebClient fluent chain. No behavioral change.
    float[] extractEmbeddingFromAiService(String imageBase64) {
        FaceEmbeddingResponse response = webClientBuilder
                .baseUrl(aiServiceBaseUrl)
                .build()
                .post()
                .uri("/extract-face")
                .bodyValue(Map.of("image_base64", imageBase64))
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, clientResponse ->
                        clientResponse.bodyToMono(String.class).map(body ->
                                new IllegalArgumentException("AI service rejected image: " + body)))
                .onStatus(HttpStatusCode::is5xxServerError, clientResponse ->
                        clientResponse.bodyToMono(String.class).map(body ->
                                new RuntimeException("AI service error: " + body)))
                .bodyToMono(FaceEmbeddingResponse.class)
                .block(); // blocking is acceptable here; service is internal

        if (response == null || response.getEmbedding() == null || response.getEmbedding().isEmpty()) {
            throw new RuntimeException("AI service returned an empty embedding.");
        }

        // For authentication, more than one face in frame is ambiguous and a
        // potential attack vector (e.g. an attacker beside the victim). Require
        // exactly one face rather than silently using the largest.
        if (response.getFaceCount() > 1) {
            throw new IllegalArgumentException(
                    "Multiple faces detected. Make sure only your face is visible.");
        }

        return toFloatArray(response.getEmbedding());
    }

    /**
     * Converts a {@code List<Float>} to a primitive {@code float[]}.
     */
    private static float[] toFloatArray(List<Float> list) {
        float[] arr = new float[list.size()];
        for (int i = 0; i < list.size(); i++) {
            arr[i] = list.get(i);
        }
        return arr;
    }

    /**
     * Converts a float array to a PostgreSQL vector literal accepted by
     * {@link UserRepository#findByFaceEmbeddingNearest}.
     *
     * <p>Example output: {@code "[0.12,-0.34,0.56,...]"}
     */
    public static String toVectorLiteral(float[] embedding) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < embedding.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(embedding[i]);
        }
        sb.append(']');
        return sb.toString();
    }
}
