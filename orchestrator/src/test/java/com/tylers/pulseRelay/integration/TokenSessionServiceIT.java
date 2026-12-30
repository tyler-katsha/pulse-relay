package com.tylers.pulseRelay.integration;

import com.tylers.pulseRelay.utils.TokenSessionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(TestcontainersConfig.class)
@ActiveProfiles("test")
@DisplayName("TokenSessionService Redis Lua Integration Tests")
class TokenSessionServiceIT {

    @Autowired
    private TokenSessionService tokenSessionService;

    @Test
    @DisplayName("Create, rotate, detect reuse, and revoke session in real Redis")
    void fullRefreshTokenLifecycle() {
        long userId = 99L;
        String familyId = UUID.randomUUID().toString();

        // 1. Create family -> format: userId.familyId.secret
        String compositeToken = tokenSessionService.createTokenFamily(userId, familyId);
        String originalSecret = compositeToken.split("\\.")[2];

        // 2. Valid rotation returns a new secret
        String rotatedSecret = tokenSessionService.rotateToken(userId, familyId, originalSecret);
        assertNotNull(rotatedSecret);
        assertNotEquals(originalSecret, rotatedSecret);

        // 3. Reusing the old secret triggers reuse detection (-1) and revokes family
        SecurityException reuseEx = assertThrows(
                SecurityException.class,
                () -> tokenSessionService.rotateToken(userId, familyId, originalSecret)
        );
        assertTrue(reuseEx.getMessage().contains("Security breach"));

        // 4. Subsequent use of the previously valid rotated secret fails because family was revoked
        assertThrows(
                SecurityException.class,
                () -> tokenSessionService.rotateToken(userId, familyId, rotatedSecret)
        );
    }
}