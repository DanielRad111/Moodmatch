package com.moodmatch.service;

import com.moodmatch.dto.AuthResponse;
import com.moodmatch.dto.FaceAuthRequest;
import com.moodmatch.entity.User;
import com.moodmatch.repository.UserRepository;
import com.moodmatch.security.JwtTokenProvider;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link FaceAuthService}.
 *
 * <p>The network call to the AI microservice ({@code extractEmbeddingFromAiService})
 * is stubbed via a Mockito spy, so these tests exercise the real registration,
 * collision-guard, login, and deletion logic without any HTTP traffic.
 */
@ExtendWith(MockitoExtension.class)
class FaceAuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private JwtTokenProvider tokenProvider;
    @Mock
    private WebClient.Builder webClientBuilder;

    private FaceAuthService service;

    private static final float[] EMBEDDING = {0.1f, 0.2f, 0.3f};

    @BeforeEach
    void setUp() {
        service = spy(new FaceAuthService(userRepository, tokenProvider, webClientBuilder));
    }

    private FaceAuthRequest request() {
        FaceAuthRequest req = new FaceAuthRequest();
        req.setImageBase64("data:image/jpeg;base64,AAAA");
        return req;
    }

    private void stubTokens() {
        when(tokenProvider.generateAccessToken(anyLong())).thenReturn("access");
        when(tokenProvider.generateRefreshToken(anyLong())).thenReturn("refresh");
        when(tokenProvider.getAccessTokenExpirationMs()).thenReturn(3600L);
    }

    // -----------------------------------------------------------------------
    // registerFace
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("registerFace stores the embedding and returns tokens when no collision")
    void registerSuccess() {
        User user = User.builder().id(1L).email("a@b.com").username("a").build();
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        doReturn(EMBEDDING).when(service).extractEmbeddingFromAiService(anyString());
        when(userRepository.findByFaceEmbeddingNearestExcludingUser(anyString(), anyDouble(), eq(1L)))
                .thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        stubTokens();

        AuthResponse response = service.registerFace(1L, request());

        assertThat(response.getAccessToken()).isEqualTo("access");
        assertThat(user.getFaceEmbedding()).isEqualTo(EMBEDDING);
        verify(userRepository).save(user);
    }

    @Test
    @DisplayName("registerFace is rejected when the face already belongs to another account")
    void registerCollision() {
        User caller = User.builder().id(1L).email("a@b.com").username("a").build();
        User other = User.builder().id(2L).email("c@d.com").username("c").build();
        when(userRepository.findById(1L)).thenReturn(Optional.of(caller));
        doReturn(EMBEDDING).when(service).extractEmbeddingFromAiService(anyString());
        when(userRepository.findByFaceEmbeddingNearestExcludingUser(anyString(), anyDouble(), eq(1L)))
                .thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.registerFace(1L, request()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already registered to another account");

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("registerFace throws when the user does not exist")
    void registerUserNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.registerFace(99L, request()))
                .isInstanceOf(EntityNotFoundException.class);

        verify(userRepository, never()).save(any());
    }

    // -----------------------------------------------------------------------
    // loginFace
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("loginFace returns tokens for the nearest matching user")
    void loginSuccess() {
        User user = User.builder().id(3L).email("e@f.com").username("e").build();
        doReturn(EMBEDDING).when(service).extractEmbeddingFromAiService(anyString());
        when(userRepository.findMinFaceDistance(anyString())).thenReturn(Optional.of(0.2));
        when(userRepository.findByFaceEmbeddingNearest(anyString(), anyDouble()))
                .thenReturn(Optional.of(user));
        stubTokens();

        AuthResponse response = service.loginFace(request());

        assertThat(response.getAccessToken()).isEqualTo("access");
        assertThat(response.getUser().getId()).isEqualTo(3L);
    }

    @Test
    @DisplayName("loginFace throws when no face matches within the threshold")
    void loginNoMatch() {
        doReturn(EMBEDDING).when(service).extractEmbeddingFromAiService(anyString());
        when(userRepository.findMinFaceDistance(anyString())).thenReturn(Optional.of(0.9));
        when(userRepository.findByFaceEmbeddingNearest(anyString(), anyDouble()))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loginFace(request()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Face not recognised");

        verify(tokenProvider, never()).generateAccessToken(anyLong());
    }

    // -----------------------------------------------------------------------
    // deleteFace
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("deleteFace clears a registered embedding")
    void deleteSuccess() {
        User user = User.builder().id(4L).email("g@h.com").username("g").build();
        user.setFaceEmbedding(EMBEDDING);
        when(userRepository.findById(4L)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        service.deleteFace(4L);

        assertThat(user.getFaceEmbedding()).isNull();
        verify(userRepository).save(user);
    }

    @Test
    @DisplayName("deleteFace throws when no face is registered")
    void deleteNoFace() {
        User user = User.builder().id(4L).email("g@h.com").username("g").build();
        when(userRepository.findById(4L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.deleteFace(4L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No face is registered");

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("deleteFace throws when the user does not exist")
    void deleteUserNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteFace(99L))
                .isInstanceOf(EntityNotFoundException.class);
    }

    // -----------------------------------------------------------------------
    // toVectorLiteral (pure helper)
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("toVectorLiteral formats a float array as a pgvector literal")
    void vectorLiteralFormat() {
        assertThat(FaceAuthService.toVectorLiteral(new float[]{0.1f, -0.2f, 0.3f}))
                .isEqualTo("[0.1,-0.2,0.3]");
        assertThat(FaceAuthService.toVectorLiteral(new float[]{1.5f}))
                .isEqualTo("[1.5]");
    }
}
