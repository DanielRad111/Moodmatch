package com.moodmatch.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link JwtTokenProvider}.
 *
 * <p>Verifies signing/verification round-trips and that invalid tokens
 * (expired, tampered, malformed) are rejected without leaking exceptions.
 */
class JwtTokenProviderTest {

    // HS256 requires a key of at least 256 bits (32 bytes).
    private static final String SECRET = "test-secret-key-that-is-long-enough-for-hs256-aaaa";
    private static final long ACCESS_MS = 3_600_000L;   // 1 hour
    private static final long REFRESH_MS = 86_400_000L; // 1 day

    private JwtTokenProvider newProvider(long accessMs) {
        return new JwtTokenProvider(SECRET, accessMs, REFRESH_MS);
    }

    @Test
    @DisplayName("a freshly generated access token validates and resolves the user id")
    void accessTokenRoundTrip() {
        JwtTokenProvider provider = newProvider(ACCESS_MS);

        String token = provider.generateAccessToken(42L);

        assertThat(provider.validateToken(token)).isTrue();
        assertThat(provider.getUserIdFromToken(token)).isEqualTo(42L);
    }

    @Test
    @DisplayName("a freshly generated refresh token validates and resolves the user id")
    void refreshTokenRoundTrip() {
        JwtTokenProvider provider = newProvider(ACCESS_MS);

        String token = provider.generateRefreshToken(7L);

        assertThat(provider.validateToken(token)).isTrue();
        assertThat(provider.getUserIdFromToken(token)).isEqualTo(7L);
    }

    @Test
    @DisplayName("an expired token fails validation")
    void expiredToken() {
        // Negative expiry → the token is already expired the moment it is issued.
        JwtTokenProvider provider = newProvider(-1_000L);

        String token = provider.generateAccessToken(1L);

        assertThat(provider.validateToken(token)).isFalse();
    }

    @Test
    @DisplayName("a tampered token fails validation")
    void tamperedToken() {
        JwtTokenProvider provider = newProvider(ACCESS_MS);
        String token = provider.generateAccessToken(1L);

        // Flip the last character of the signature.
        char last = token.charAt(token.length() - 1);
        char swapped = last == 'A' ? 'B' : 'A';
        String tampered = token.substring(0, token.length() - 1) + swapped;

        assertThat(provider.validateToken(tampered)).isFalse();
    }

    @Test
    @DisplayName("a malformed string fails validation instead of throwing")
    void malformedToken() {
        JwtTokenProvider provider = newProvider(ACCESS_MS);

        assertThat(provider.validateToken("not.a.valid.jwt")).isFalse();
        assertThat(provider.validateToken("")).isFalse();
    }

    @Test
    @DisplayName("a token signed with a different key is rejected")
    void wrongSigningKey() {
        JwtTokenProvider issuer = newProvider(ACCESS_MS);
        JwtTokenProvider verifier = new JwtTokenProvider(
                "a-completely-different-secret-key-also-32-bytes-long", ACCESS_MS, REFRESH_MS);

        String token = issuer.generateAccessToken(1L);

        assertThat(verifier.validateToken(token)).isFalse();
    }
}
