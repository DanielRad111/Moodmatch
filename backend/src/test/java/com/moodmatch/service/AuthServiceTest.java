package com.moodmatch.service;

import com.moodmatch.dto.AuthResponse;
import com.moodmatch.dto.LoginRequest;
import com.moodmatch.dto.RegisterRequest;
import com.moodmatch.entity.User;
import com.moodmatch.repository.UserRepository;
import com.moodmatch.security.JwtTokenProvider;
import com.moodmatch.security.UserPrincipal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link AuthService}. All collaborators are mocked; no Spring
 * context, database, or network is involved.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private JwtTokenProvider tokenProvider;

    @InjectMocks
    private AuthService authService;

    private RegisterRequest registerRequest() {
        return RegisterRequest.builder()
                .username("alice")
                .email("alice@example.com")
                .password("plaintext")
                .firstName("Alice")
                .lastName("Smith")
                .build();
    }

    // -----------------------------------------------------------------------
    // register
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("register persists a user with an ENCODED password and returns tokens")
    void registerSuccess() {
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
        when(userRepository.existsByUsername("alice")).thenReturn(false);
        when(passwordEncoder.encode("plaintext")).thenReturn("ENCODED");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(1L);
            return u;
        });
        when(tokenProvider.generateAccessToken(anyLong())).thenReturn("access");
        when(tokenProvider.generateRefreshToken(anyLong())).thenReturn("refresh");
        when(tokenProvider.getAccessTokenExpirationMs()).thenReturn(3600L);

        AuthResponse response = authService.register(registerRequest());

        assertThat(response.getAccessToken()).isEqualTo("access");
        assertThat(response.getRefreshToken()).isEqualTo("refresh");
        assertThat(response.getUser().getEmail()).isEqualTo("alice@example.com");

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getPassword())
                .as("password must be hashed, never stored in plaintext")
                .isEqualTo("ENCODED")
                .isNotEqualTo("plaintext");
    }

    @Test
    @DisplayName("register rejects a duplicate email and never saves")
    void registerDuplicateEmail() {
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(registerRequest()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Email is already in use");

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("register rejects a duplicate username and never saves")
    void registerDuplicateUsername() {
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
        when(userRepository.existsByUsername("alice")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(registerRequest()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Username is already taken");

        verify(userRepository, never()).save(any());
    }

    // -----------------------------------------------------------------------
    // login
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("login authenticates and returns a token pair for the principal")
    void loginSuccess() {
        UserPrincipal principal = new UserPrincipal(5L, "bob@example.com", "bob", "ENCODED", List.of());
        Authentication authentication = org.mockito.Mockito.mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn(principal);
        when(authenticationManager.authenticate(any())).thenReturn(authentication);

        User user = User.builder().id(5L).email("bob@example.com").username("bob").build();
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(tokenProvider.generateAccessToken(any(Authentication.class))).thenReturn("access");
        when(tokenProvider.generateRefreshToken(5L)).thenReturn("refresh");
        when(tokenProvider.getAccessTokenExpirationMs()).thenReturn(3600L);

        LoginRequest request = new LoginRequest();
        request.setEmail("bob@example.com");
        request.setPassword("plaintext");

        AuthResponse response = authService.login(request);

        assertThat(response.getAccessToken()).isEqualTo("access");
        assertThat(response.getUser().getId()).isEqualTo(5L);
    }

    @Test
    @DisplayName("login propagates bad-credential failures from the auth manager")
    void loginBadCredentials() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        LoginRequest request = new LoginRequest();
        request.setEmail("bob@example.com");
        request.setPassword("wrong");

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(BadCredentialsException.class);

        verify(tokenProvider, never()).generateAccessToken(any(Authentication.class));
    }

    // -----------------------------------------------------------------------
    // refreshToken
    // -----------------------------------------------------------------------

    @Test
    @DisplayName("refresh issues a new token pair for a valid refresh token")
    void refreshSuccess() {
        when(tokenProvider.validateToken("valid-refresh")).thenReturn(true);
        when(tokenProvider.getUserIdFromToken("valid-refresh")).thenReturn(9L);
        User user = User.builder().id(9L).email("carol@example.com").username("carol").build();
        when(userRepository.findById(9L)).thenReturn(Optional.of(user));
        when(tokenProvider.generateAccessToken(9L)).thenReturn("new-access");
        when(tokenProvider.generateRefreshToken(9L)).thenReturn("new-refresh");
        when(tokenProvider.getAccessTokenExpirationMs()).thenReturn(3600L);

        AuthResponse response = authService.refreshToken("valid-refresh");

        assertThat(response.getAccessToken()).isEqualTo("new-access");
        assertThat(response.getRefreshToken()).isEqualTo("new-refresh");
    }

    @Test
    @DisplayName("refresh rejects an invalid token")
    void refreshInvalid() {
        when(tokenProvider.validateToken("bad")).thenReturn(false);

        assertThatThrownBy(() -> authService.refreshToken("bad"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid refresh token");

        verify(userRepository, never()).findById(anyLong());
    }
}
