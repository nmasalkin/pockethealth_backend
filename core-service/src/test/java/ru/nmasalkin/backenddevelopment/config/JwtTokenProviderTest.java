package ru.nmasalkin.backenddevelopment.config;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import ru.nmasalkin.backenddevelopment.entity.User;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtTokenProviderTest {
    @Test
    void accessAndRefreshTokensAreNotInterchangeable() {
        JwtTokenProvider tokens = new JwtTokenProvider();
        ReflectionTestUtils.setField(tokens, "secret", UUID.randomUUID().toString());
        ReflectionTestUtils.setField(tokens, "accessTokenValidity", 60000L);
        ReflectionTestUtils.setField(tokens, "refreshTokenValidity", 3600000L);
        tokens.init();
        User user = User.builder().id(UUID.randomUUID()).email("test@example.invalid").build();
        String access = tokens.generateAccessToken(user);
        String refresh = tokens.generateRefreshToken(user);
        assertTrue(tokens.isValidToken(access));
        assertTrue(tokens.isRefreshToken(refresh));
        assertFalse(tokens.isRefreshToken(access));
        assertFalse(tokens.isValidToken(refresh));
        assertFalse(tokens.isValidToken(access + "x"));
        assertFalse(tokens.isRefreshToken(null));
    }
}
